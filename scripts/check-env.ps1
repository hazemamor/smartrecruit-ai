# Phase 1 : vérifie les outils nécessaires (Windows PowerShell)
$tools = @(
  @{ Name = "Git";     Cmd = "git";    Args = "--version" },
  @{ Name = "Java";    Cmd = "java";   Args = "-version" },
  @{ Name = "Maven";   Cmd = "mvn";    Args = "-v" },
  @{ Name = "Node";    Cmd = "node";   Args = "-v" },
  @{ Name = "npm";     Cmd = "npm";    Args = "-v" },
  @{ Name = "Docker";  Cmd = "docker"; Args = "--version" },
  @{ Name = "Angular"; Cmd = "ng";     Args = "version --skip-confirmation" }
)
Write-Host "Verification de l'environnement SmartRecruit AI`n"
foreach ($t in $tools) {
  if (Get-Command $t.Cmd -ErrorAction SilentlyContinue) {
    $v = (& $t.Cmd $t.Args.Split(" ") 2>&1 | Select-Object -First 1)
    Write-Host ("  [ok]  {0,-8} {1}" -f $t.Name, $v) -ForegroundColor Green
  } else {
    Write-Host ("  [KO]  {0,-8} non installe" -f $t.Name) -ForegroundColor Red
  }
}
Write-Host "`nAttendu : Java 21, Maven 3.9+, Node 20 ou 22, Docker 24+."
