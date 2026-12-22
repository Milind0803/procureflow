# Contributing

1. Branch from `main`: `git checkout -b feature/short-name`
2. Keep controllers thin, rules in services or `domain`, DTOs at the API edge
3. Schema changes: new Flyway file only
4. Add tests for the valid, invalid and unauthorised cases
5. Run `mvn test` and `npm run build` before a pull request
6. Never commit `.env`, keys, passwords or real supplier data

## First Git push (PowerShell)
```powershell
git init
git add .
git status          # confirm .env is NOT listed
git commit -m "ProcureFlow AI"
git branch -M main
git remote add origin https://github.com/<you>/procureflow-ai.git
git push -u origin main
```
