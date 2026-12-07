#!/usr/bin/env bash
# Phase 1 : vérifie les outils nécessaires
ok=0
check() {
  if command -v "$2" >/dev/null 2>&1; then printf "  [ok]  %-10s %s\n" "$1" "$($3 2>&1 | head -n1)"; else printf "  [KO]  %-10s non installé\n" "$1"; ok=1; fi
}
echo "Vérification de l'environnement SmartRecruit AI"
check Git git "git --version"
check Java java "java -version"
check Maven mvn "mvn -v"
check Node node "node -v"
check npm npm "npm -v"
check Docker docker "docker --version"
check Compose docker "docker compose version"
check Angular ng "ng version --skip-confirmation"
echo; echo "Attendu : Java 21, Maven 3.9+, Node 20 ou 22, Docker 24+."
exit $ok
