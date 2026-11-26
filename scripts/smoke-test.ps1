# Live smoke test of the running application (http://localhost:8080). Usage: powershell -File scripts/smoke-test.ps1
$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080/api/v1'
$script:fail = 0

function Call($method, $path, $body = $null, $token = $null) {
    $h = @{}
    if ($token) { $h['Authorization'] = "Bearer $token" }
    try {
        $args = @{ Method = $method; Uri = "$base$path"; Headers = $h; TimeoutSec = 20; UseBasicParsing = $true; ContentType = 'application/json' }
        if ($body) { $args['Body'] = ($body | ConvertTo-Json -Depth 6) }
        $r = Invoke-WebRequest @args
        return @{ status = [int]$r.StatusCode; body = ($(if ($r.Content) { $r.Content | ConvertFrom-Json } else { $null })) }
    } catch {
        $resp = $_.Exception.Response
        if (-not $resp) { throw }
        $text = (New-Object IO.StreamReader($resp.GetResponseStream())).ReadToEnd()
        return @{ status = [int]$resp.StatusCode; body = ($(if ($text) { $text | ConvertFrom-Json } else { $null })) }
    }
}
function Check($name, $actual, $expected) {
    if ($actual -eq $expected) { Write-Host "PASS  $name ($actual)" } else { Write-Host "FAIL  $name expected=$expected actual=$actual"; $script:fail++ }
}

$login = Call POST /auth/login @{ email = 'alice@ebookstore.com'; password = 'Customer@123' }
Check 'login alice' $login.status 200
$t = $login.body.accessToken
Check 'login bad password' (Call POST /auth/login @{ email = 'alice@ebookstore.com'; password = 'wrong' }).status 401
Check 'no token -> 401' (Call GET /cart).status 401
Check 'customer on admin API -> 403' (Call PATCH "/admin/orders/$([guid]::NewGuid())/status" @{ status = 'PROCESSING' } $t).status 403
Check 'invalid jwt -> 401' (Call GET /cart $null 'abc.def.ghi').status 401

$email = "smoke$([guid]::NewGuid().ToString('N').Substring(0,8))@example.com"
$reg = Call POST /auth/register @{ email = $email; password = 'Str0ngPass!'; firstName = 'Smoke'; lastName = 'Test' }
Check 'register' $reg.status 201
Check 'duplicate register -> 409' (Call POST /auth/register @{ email = $email; password = 'Str0ngPass!'; firstName = 'Smoke'; lastName = 'Test' }).status 409
Check 'register invalid -> 400' (Call POST /auth/register @{ email = 'bad'; password = '1'; firstName = ''; lastName = '' }).status 400
Check 'profile' (Call GET /users/profile $null $t).body.email 'alice@ebookstore.com'

Check 'books page' (Call GET '/books?size=5').body.content.Count 5
Check 'search by keyword' ((Call GET '/books/search?keyword=clean').body.totalElements -ge 1) $true
Check 'search by isbn' (Call GET '/books/search?isbn=9780132350884').body.content[0].title 'Clean Code'
Check 'price filter + sort' ((Call GET '/books?minPrice=10&maxPrice=20&sortBy=price&direction=desc').status) 200
Check 'invalid sort -> 400' (Call GET '/books?sortBy=foo').status 400
$cats = (Call GET /categories).body
Check 'categories' $cats.Count 8
Check 'books by category' (Call GET "/books/category/$($cats[0].id)").status 200
$pubs = (Call GET /publishers).body
Check 'publishers' $pubs.Count 6
Check 'books by publisher' (Call GET "/books/publisher/$($pubs[0].id)").status 200
$clean = (Call GET '/books/search?isbn=9780132350884').body.content[0]
Check 'book detail has delivery date' ($null -ne (Call GET "/books/$($clean.id)").body.estimatedDeliveryDate) $true
Check 'related books' ((Call GET "/books/$($clean.id)/related").body.Count -ge 1) $true

# Cart
$null = Call DELETE /cart $null $t
$add = Call POST /cart/items @{ bookId = $clean.id; quantity = 2 } $t
Check 'add to cart' $add.status 200
Check 'cart totalQuantity' $add.body.totalQuantity 2
Check 'add qty 0 -> 400' (Call POST /cart/items @{ bookId = $clean.id; quantity = 0 } $t).status 400
Check 'add above per-item max -> 400' (Call POST /cart/items @{ bookId = $clean.id; quantity = 20 } $t).status 400
Check 'add above stock -> 409' (Call POST /cart/items @{ bookId = (Call GET '/books/search?isbn=9780756404741').body.content[0].id; quantity = 6 } $t).status 409
Check 'update qty' (Call PUT "/cart/items/$($clean.id)" @{ quantity = 3 } $t).body.totalQuantity 3

# Address + order history + recommendations
$addr = (Call GET /addresses $null $t).body[0]
Check 'addresses' ($null -ne $addr) $true
Check 'order history' ((Call GET /orders $null $t).body.totalElements -ge 2) $true
$first = (Call GET /orders $null $t).body.content | Where-Object { $_.status -eq 'DELIVERED' } | Select-Object -First 1
Check 'buy again' (Call POST "/orders/$($first.id)/buy-again" $null $t).status 200
Check 'previous purchases' ((Call GET /orders/previous-purchases $null $t).body.Count -ge 1) $true
Check 'recommendations' ((Call GET /recommendations $null $t).body.Count -ge 1) $true
Check 'balance' ((Call GET /rewards/balance $null $t).body.balance -ge 0) $true

# Checkout + pay with points
$null = Call DELETE /cart $null $t
$null = Call POST /cart/items @{ bookId = $clean.id; quantity = 1 } $t
$bad = Call POST /orders/checkout @{ addressId = [guid]::NewGuid() } $t
Check 'checkout unknown address -> 404' $bad.status 404
$order = Call POST /orders/checkout @{ addressId = $addr.id; pointsToRedeem = 10 } $t
Check 'checkout' $order.status 201
Check 'order PENDING_PAYMENT' $order.body.status 'PENDING_PAYMENT'
Check 'points discount' $order.body.pointsDiscount 1
$fail1 = Call POST /payments/initiate @{ orderId = $order.body.id; method = 'CREDIT_CARD'; cardLastFour = '0000' } $t
Check 'declined payment -> 402' $fail1.status 402
Check 'order PAYMENT_FAILED' (Call GET "/orders/$($order.body.id)" $null $t).body.status 'PAYMENT_FAILED'
$null = Call POST /cart/items @{ bookId = $clean.id; quantity = 1 } $t
$order2 = Call POST /orders/checkout @{ addressId = $addr.id; pointsToRedeem = 10 } $t
$pay = Call POST /payments/initiate @{ orderId = $order2.body.id; method = 'CREDIT_CARD'; cardLastFour = '4242'; cardHolderName = 'Alice' } $t
Check 'payment success' $pay.status 201
Check 'payment status' $pay.body.status 'SUCCESS'
Check 'duplicate payment -> 409' (Call POST /payments/initiate @{ orderId = $order2.body.id; method = 'UPI'; upiId = 'alice@upi' } $t).status 409
Check 'order CONFIRMED' (Call GET "/orders/$($order2.body.id)" $null $t).body.status 'CONFIRMED'
Check 'get payment' (Call GET "/payments/$($pay.body.id)" $null $t).status 200
Check 'points deducted' ((((Call GET /rewards/transactions $null $t).body.content | Where-Object { $_.type -eq 'REDEEM' }) | Measure-Object).Count -ge 1) $true

# Another customer cannot see this order
$bob = (Call POST /auth/login @{ email = 'bob@ebookstore.com'; password = 'Customer@123' }).body.accessToken
Check "other customer's order -> 404" (Call GET "/orders/$($order2.body.id)" $null $bob).status 404
Check "other customer's payment -> 404" (Call GET "/payments/$($pay.body.id)" $null $bob).status 404

# Cancel within 48h, then duplicate cancel
$cancel = Call POST "/orders/$($order2.body.id)/cancel" $null $t
Check 'cancel' $cancel.status 200
Check 'cancelled status' $cancel.body.status 'CANCELLED'
Check 'payment refunded' $cancel.body.payment.status 'REFUNDED'
Check 'duplicate cancel -> 422' (Call POST "/orders/$($order2.body.id)/cancel" $null $t).status 422
Check 'points restored' ((((Call GET /rewards/transactions $null $t).body.content | Where-Object { $_.type -eq 'RESTORE' }) | Measure-Object).Count -ge 1) $true

# Cancel > 48h (seeded order, 40 days old)
$old = (Call GET '/orders?size=50' $null $t).body.content | Where-Object { $_.orderNumber -eq 'EBS-SEED-0002' }
Check 'cancel delivered/old order -> 422' (Call POST "/orders/$($old.id)/cancel" $null $t).status 422

# COD
$null = Call DELETE /cart $null $t
$null = Call POST /cart/items @{ bookId = $clean.id; quantity = 1 } $t
$o3 = Call POST /orders/checkout @{ addressId = $addr.id } $t
$cod = Call POST /payments/initiate @{ orderId = $o3.body.id; method = 'CASH_ON_DELIVERY' } $t
Check 'COD' $cod.body.status 'PENDING_COD'

# Admin
$admin = (Call POST /auth/login @{ email = 'admin@ebookstore.com'; password = 'Admin@123' }).body.accessToken
Check 'admin ships order' (Call PATCH "/admin/orders/$($o3.body.id)/status" @{ status = 'PROCESSING' } $admin).body.status 'PROCESSING'
Check 'admin on customer API -> 403' (Call GET /cart $null $admin).status 403

# Swagger
Check 'swagger ui' ((Invoke-WebRequest -UseBasicParsing 'http://localhost:8080/swagger-ui/index.html' -TimeoutSec 20).StatusCode) 200
$api = Invoke-RestMethod 'http://localhost:8080/v3/api-docs' -TimeoutSec 20
Check 'api-docs paths' ($api.paths.PSObject.Properties.Name.Count -ge 30) $true

Write-Host "`nFailures: $script:fail"
exit $script:fail
