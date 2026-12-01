param(
    [string]$BaseUrl = "http://localhost:8080/api",
    [string]$SupplierName = ("Fornecedor Exemplo " + (Get-Date -Format "yyyyMMdd-HHmmss"))
)

$ErrorActionPreference = "Stop"

function Send-Json($Method, $Path, $Body) {
    $json = $Body | ConvertTo-Json -Depth 8
    $bytes = [Text.Encoding]::UTF8.GetBytes($json)
    $response = Invoke-WebRequest -UseBasicParsing -Method $Method -Uri ($BaseUrl + $Path) -ContentType "application/json; charset=utf-8" -Body $bytes
    [Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray()) | ConvertFrom-Json
}

function Get-Json($Path) {
    $response = Invoke-WebRequest -UseBasicParsing -Uri ($BaseUrl + $Path)
    [Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray()) | ConvertFrom-Json
}

function Upload-Pdf($SupplierId, $Path) {
    $responseFile = [IO.Path]::GetTempFileName()
    try {
        & curl.exe --fail-with-body --silent --show-error -F "supplierId=$SupplierId" -F ("file=@" + $Path + ";type=application/pdf") ($BaseUrl + "/imports") --output $responseFile
        if ($LASTEXITCODE -ne 0) { throw "Falha ao enviar PDF." }
        [IO.File]::ReadAllText($responseFile) | ConvertFrom-Json
    } finally {
        Remove-Item -LiteralPath $responseFile
    }
}

$products = @{}
$definitions = @(
    @{ name = "ACUCAR DE COCO"; code = "PROF-1076"; unit = "KG" },
    @{ name = "DOCANTE STEVIA COLOR ANDINA 40G"; code = "PROF-1077"; unit = "UN" }
)
foreach ($definition in $definitions) {
    $existing = Get-Json ("/products?q=" + [Uri]::EscapeDataString($definition.code))
    $product = $existing | Where-Object { $_.code -eq $definition.code } | Select-Object -First 1
    if ($null -eq $product) {
        $product = Send-Json POST "/products" @{
            code = $definition.code; name = $definition.name; category = "Produtos do professor"; unit = $definition.unit
            purchasePrice = 0; salePrice = 0; stock = 0; minimumStock = 0; status = "Ativo"
        }
    }
    $products[$definition.name] = $product.id
}

foreach ($number in @(1, 2)) {
    $supplier = Send-Json POST "/suppliers" @{ name = ($SupplierName + " - " + $number); email = ""; phone = "" }
    $filename = "Fornecedor_" + $number + ".pdf"
    $view = Upload-Pdf $supplier.id (Join-Path $PSScriptRoot $filename)
    if ($view.batch.status -in @("FALHA", "DUPLICADA")) { throw $view.batch.error }
    $importId = $view.batch.id
    foreach ($item in $view.items) {
        $view = Send-Json PUT ("/imports/" + $importId + "/items/" + $item.id) @{
            reference = $item.reference; description = $item.description; unit = $item.unit
            packaging = $item.packaging; quantity = $item.quantity; price = $item.price
            productId = $products[$item.description]
        }
    }
    $confirmed = Send-Json POST ("/imports/" + $importId + "/confirm") @{}
    Write-Host ($filename + " | Importacao: " + $importId + " | Status: " + $confirmed.batch.status)
    $confirmed.items | Select-Object reference, description, unit, packaging, price, classification, error | Format-Table -AutoSize
    $records = Get-Json ("/imports/history?importId=" + $importId)
    Write-Host ("Precos validos no historico: " + @($records).Count)
}
Write-Host "Fornecedor 1: quatro precos NOVO. Fornecedor 2: quatro pendencias por unidade ausente."
Write-Host "Nenhuma unidade foi inventada. Corrija manualmente apos conferir a apresentacao comercial."
Write-Host "Os PDFs originais foram preservados e nao representam datas sucessivas do mesmo fornecedor."