# SmartRecruit AI

Plateforme web de recrutement : offres, candidatures, CV et entretiens, avec trois espaces (Admin, Recruteur, Candidat).
Ce dépôt couvre les **phases 1 à 6** du plan. L'IA (analyse de CV, matching, agent, RAG) viendra ensuite : la base utilise déjà l'image `pgvector`.

| Couche | Technologie |
|---|---|
| Frontend | Angular 18, Angular Material, TypeScript |
| Backend | Java 21, Spring Boot 3.3, Spring Security, JWT, BCrypt, JPA, Flyway |
| Base | PostgreSQL 16 + pgvector (Docker) |
| Doc API | OpenAPI / Swagger UI |

## Démarrage rapide (tout en Docker)

```bash
cp .env.example .env        # puis changez POSTGRES_PASSWORD et JWT_SECRET
docker compose up --build
```

- Application : http://localhost:4200
- API / Swagger : http://localhost:8081/swagger-ui.html
- Comptes (créés au premier démarrage) : `admin@smartrecruit.dev` / `Admin#12345`.
  Avec `SEED_DEMO=true` : `recruiter@smartrecruit.local` / `Recruiter#123` et `candidate@smartrecruit.local` / `Candidate#123`, plus 3 offres.

## Phase par phase

### Phase 1 - Environnement
```bash
./scripts/check-env.sh          # Linux / macOS
.\scripts\check-env.ps1         # Windows PowerShell
git init && git add . && git commit -m "chore: initial project structure"
git branch -M main
git remote add origin https://github.com/<votre-compte>/smartrecruit-ai.git
git push -u origin main
git checkout -b develop
```
- Versions attendues : Java 21, Maven 3.9+, Node 20/22, Docker 24+, Angular CLI 18 (`npm i -g @angular/cli@18`).
- IntelliJ : ouvrir `backend/smartrecruit-api/pom.xml` en tant que projet Maven, activer *Annotation Processing* (Lombok).
- VS Code : ouvrir la racine, installer les extensions recommandées (fichier `.vscode/extensions.json`).

### Phase 2 - Base de données
```bash
docker compose up -d db
docker exec -it smartrecruit-db psql -U smartrecruit -d smartrecruit -c "\dx"   # vector doit apparaître
```
Le schéma est versionné dans `backend/smartrecruit-api/src/main/resources/db/migration/V1__init_schema.sql` et appliqué par Flyway au démarrage du backend.

```mermaid
erDiagram
  users ||--o{ jobs : "crée"
  users ||--o{ resumes : "possède"
  users ||--o{ applications : "dépose"
  jobs ||--o{ applications : "reçoit"
  resumes ||--o{ applications : "joint"
  applications ||--o{ interviews : "donne lieu à"
  jobs ||--o{ job_required_skills : ""
  jobs ||--o{ job_nice_skills : ""
```

### Phases 3 à 5 - Backend
```bash
cd backend/smartrecruit-api
# variables : DB_URL, DB_USER, DB_PASSWORD, JWT_SECRET (voir .env.example)
mvn spring-boot:run
```
Organisation : `config`, `controller`, `service`, `repository`, `entity`, `dto`, `mapper`, `security`, `exception`, `enums` (comme dans le cahier des charges).

| Route | Rôles | Rôle |
|---|---|---|
| `POST /api/auth/register, login, refresh, logout` · `GET /api/auth/me` | public / connecté | Authentification (l'inscription crée toujours un CANDIDATE) |
| `GET/POST/PUT /api/jobs`, `PATCH /api/jobs/{id}/publish\|close` | candidat (lecture), recruteur, admin | Offres |
| `POST/GET /api/applications`, `PATCH /api/applications/{id}/status` | selon rôle | Candidatures |
| `POST /api/resumes/upload`, `GET /api/resumes`, `GET /api/resumes/{id}/download` | candidat / autorisés | CV |
| `POST/GET /api/interviews`, `POST .../evaluation`, `PATCH .../status` | recruteur, admin (lecture candidat) | Entretiens |
| `GET /api/dashboard/overview` | tous | Indicateurs limités aux droits |
| `GET/POST/PATCH /api/users`, `GET /api/audit` | admin | Comptes et journal d'audit |

Règles appliquées côté serveur : e-mail unique, un candidat ne voit que ses candidatures, un recruteur ne voit que ses offres et candidatures, offre clôturée = plus de candidature, pas de doublon candidature/offre, décisions réservées aux recruteurs/admins, journal d'audit des actions sensibles.

Sécurité des CV : PDF uniquement, signature `%PDF-` vérifiée, 5 Mo max, nom de stockage aléatoire, dossier privé (`storage/`), autorisation vérifiée à chaque téléchargement.

### Phase 6 - Frontend Angular
```bash
cd frontend/smartrecruit-angular
npm install
npm start            # http://localhost:4200, proxy /api -> localhost:8081
```
Structure : `core` (guards, interceptor JWT avec refresh automatique, services), `shared`, `features` (auth, dashboard, jobs, applications, resumes, interviews, users).

## Variables d'environnement
Voir `.env.example`. Ne commitez jamais `.env`, les CV réels ni les secrets.

## Suite prévue (cahier des charges)
Extraction PDF (PDFBox/Tika), analyse LLM via Spring AI, service FastAPI de matching, agent à outils contrôlés, RAG avec pgvector.

## Dépannage

**pgAdmin : « authentification par mot de passe échouée »**
1. Un PostgreSQL installé sur votre machine occupe souvent le port 5432. Le conteneur est donc exposé sur **5433** : dans pgAdmin, Host `localhost`, Port `5433`.
2. Le mot de passe n'est lu par PostgreSQL qu'à la **première** création du volume. Si vous avez changé `.env` après un premier lancement :
   `docker compose down -v` puis `docker compose up --build` (supprime les données de la base).
3. Évitez `#`, `$`, `"` dans le mot de passe du `.env`. Vérifiez les valeurs lues : `docker compose config`.
4. Test direct : `docker exec -it smartrecruit-db psql -U smartrecruit -d smartrecruit -c "select 1"`.

**Fenêtre « Se connecter pour accéder à ce site »**
Elle apparaît quand une réponse 401 réclame une authentification de navigateur. Le projet la désactive désormais (HTTP Basic coupé côté Spring, en-tête masqué dans Nginx). Reconstruisez : `docker compose up --build`. Les identifiants se saisissent uniquement sur la page de connexion de l'application.
Vérifiez aussi que le port 4200 n'est pas pris par un autre `ng serve` : `netstat -ano | findstr :4200`.
