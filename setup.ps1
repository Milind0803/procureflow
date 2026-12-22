# Creates .env with random secrets. Run from the project folder.
if (Test-Path .env) { Write-Host ".env already exists, nothing changed."; exit }
function New-Secret([int]$length) {
  $chars = [char[]](48..57 + 65..90 + 97..122)
  $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
  $bytes = New-Object byte[] $length
  $rng.GetBytes($bytes)
  -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })
}
$admin = "A1" + (New-Secret 14)
$demo  = "D1" + (New-Secret 14)
(Get-Content .env.example) `
  -replace '^DB_PASSWORD=.*', "DB_PASSWORD=$(New-Secret 24)" `
  -replace '^JWT_SECRET=.*', "JWT_SECRET=$(New-Secret 48)" `
  -replace '^ADMIN_PASSWORD=.*', "ADMIN_PASSWORD=$admin" `
  -replace '^DEMO_PASSWORD=.*', "DEMO_PASSWORD=$demo" | Set-Content .env -Encoding ascii
Write-Host "Created .env"
Write-Host "Admin: admin@demo.local / $admin"
Write-Host "Demo users password: $demo"
