# Quick check of the whole system running in Docker (docker-compose.full.yml).
# Run in PowerShell, from the project folder:   .\scripts\smoke-test.ps1
# Against the Azure VM (only the web address is open there):   .\scripts\smoke-test.ps1 -BaseUrl https://your-address.centralindia.cloudapp.azure.com
# Every line prints PASS or FAIL. Demo logins come from the seed data (demo data only).

param([string]$BaseUrl = "")

$gateway = "http://localhost:8080"
$web     = "http://localhost:5173"
$remote  = $false
if ($BaseUrl) {
    # Remote: everything goes through the web address (it forwards /api to the gateway). The gateway, /internal, health and Mailpit are private.
    $gateway = $BaseUrl.TrimEnd("/")
    $web     = $gateway
    $remote  = $true
}
$failed  = 0

function Check($name, $ok, $detail) {
    if ($ok) { Write-Host "PASS  $name" -ForegroundColor Green }
    else     { Write-Host "FAIL  $name  ($detail)" -ForegroundColor Red; $script:failed++ }
}

# Returns the HTTP status code and the body text, also for 4xx and 5xx answers.
function Call($method, $url, $token, $body) {
    $headers = @{}
    if ($token) { $headers["Authorization"] = "Bearer $token" }
    try {
        $params = @{ Method = $method; Uri = $url; Headers = $headers; UseBasicParsing = $true; TimeoutSec = 20 }
        if ($body) { $params["Body"] = ($body | ConvertTo-Json); $params["ContentType"] = "application/json" }
        $r = Invoke-WebRequest @params
        return @{ Status = [int]$r.StatusCode; Body = $r.Content }
    } catch {
        $code = 0
        if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
        return @{ Status = $code; Body = $_.Exception.Message }
    }
}

function Login($email) {
    $r = Call "POST" "$gateway/api/v1/auth/login" $null @{ email = $email; password = "Demo@12345" }
    if ($r.Status -ne 200) { return $null }
    return ($r.Body | ConvertFrom-Json).accessToken
}

Write-Host "`n--- Gateway and security ---"
if (-not $remote) {
    $r = Call "GET" "$gateway/actuator/health" $null $null
    Check "gateway health is UP" ($r.Status -eq 200 -and $r.Body -match '"status":"UP"') "status $($r.Status)"

    $r = Call "GET" "$gateway/internal/patients/1/contact" $null $null
    Check "/internal is never shown (404)" ($r.Status -eq 404) "status $($r.Status)"
}

$r = Call "GET" "$gateway/api/v1/prescriptions/upcoming" $null $null
Check "no login gives 401" ($r.Status -eq 401) "status $($r.Status)"

Write-Host "`n--- Patient (Rohan) ---"
$patient = Login "rohan.mehta@demo.test"
Check "patient login (patient-service, MySQL)" ($null -ne $patient) "no token"
if ($patient) {
    $r = Call "GET" "$gateway/api/v1/prescriptions/upcoming?days=365" $patient $null
    Check "prescriptions load (prescription-service)" ($r.Status -eq 200) "status $($r.Status)"
    $r = Call "GET" "$gateway/api/v1/medications?query=dolo" $patient $null
    Check "medicine search" ($r.Status -eq 200) "status $($r.Status)"
    $r = Call "GET" "$gateway/api/v1/fills" $patient $null
    Check "fills load (pharmacy-service)" ($r.Status -eq 200) "status $($r.Status)"
    $r = Call "GET" "$gateway/api/v1/notifications" $patient $null
    Check "reminder history (notification-service)" ($r.Status -eq 200) "status $($r.Status)"
    $r = Call "GET" "$gateway/api/v1/search/pharmacies?drugKey=paracetamol:650mg:tablet&latitude=19.06&longitude=72.83&radiusKm=10" $patient $null
    Check "pharmacy search (availability-service, Redis)" ($r.Status -eq 200) "status $($r.Status)"
    $r = Call "POST" "$gateway/api/v1/operator/scheduler/runs" $patient $null
    Check "a patient cannot use operator tools (403)" ($r.Status -eq 403) "status $($r.Status)"
}

Write-Host "`n--- Pharmacy (Meera) ---"
$pharmacy = Login "meera.kulkarni@demo.test"
Check "pharmacy login" ($null -ne $pharmacy) "no token"
if ($pharmacy) {
    $r = Call "GET" "$gateway/api/v1/fills" $pharmacy $null
    Check "pharmacy queue loads" ($r.Status -eq 200) "status $($r.Status)"
}

Write-Host "`n--- Web app and tools ---"
$r = Call "GET" "$web/" $null $null
Check "web app opens (nginx)" ($r.Status -eq 200 -and $r.Body -match "<div id=""root""") "status $($r.Status)"
$r = Call "GET" "$web/api/v1/prescriptions/upcoming" $null $null
Check "web app forwards /api to the gateway (401 from the gateway)" ($r.Status -eq 401) "status $($r.Status)"
if (-not $remote) {
    $r = Call "GET" "http://localhost:8025/" $null $null
    Check "Mailpit inbox opens" ($r.Status -eq 200) "status $($r.Status)"
}

Write-Host ""
if ($failed -eq 0) { Write-Host "All checks passed." -ForegroundColor Green }
else { Write-Host "$failed check(s) failed. Run: docker compose -f docker-compose.yml -f docker-compose.full.yml ps   and   docker compose -f docker-compose.yml -f docker-compose.full.yml logs <service>" -ForegroundColor Yellow }
exit $failed
