# Run from any directory. Keep fresh measurements outside the versioned reference reports.
param([string]$ReportDirectory)
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    if (-not $ReportDirectory) { $ReportDirectory = 'target/evaluation' }
    & .\mvnw.cmd -q verify
    if ($LASTEXITCODE -ne 0) { throw 'Maven verification failed' }
    $jar = 'target/adversax-1.0.0.jar'
    & java -Xms128m -Xmx512m -cp $jar com.adversax.benchmark.Evaluation $ReportDirectory
    if ($LASTEXITCODE -ne 0) { throw 'Evaluation failed' }
    & java -Xms128m -Xmx512m -cp $jar com.adversax.benchmark.ExecutionSensitivity |
        Set-Content -Encoding ascii (Join-Path $ReportDirectory 'execution-sensitivity.csv')
    if ($LASTEXITCODE -ne 0) { throw 'Sensitivity evaluation failed' }
} finally {
    Pop-Location
}
