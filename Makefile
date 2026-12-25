# Poshan AI: local development commands. Deployment lives in the poshan-ai-config repository.
SHELL := /bin/sh
JAVA_HOME ?= $(shell /usr/libexec/java_home -v 21 2>/dev/null)
export JAVA_HOME

.PHONY: help dev-up dev-down dev-reset api-run web-run test api-test web-test e2e sample-data docs images

help: ## Show this help
	@grep -E '^[a-z0-9-]+:.*## ' $(MAKEFILE_LIST) | awk -F ':.*## ' '{printf "  %-12s %s\n", $$1, $$2}'

dev-up: ## Start Postgres, Keycloak (with realm) and Mailpit
	docker compose up -d --build --wait postgres keycloak mailpit
	docker compose up --build --exit-code-from keycloak-config keycloak-config

dev-down: ## Stop the development stack, keeping data
	docker compose down

dev-reset: ## Stop the development stack and delete its data
	docker compose down --volumes

api-run: ## Run poshan-api against the development stack
	cd poshan-api && SPRING_PROFILES_ACTIVE=local ./gradlew bootRun

web-run: ## Run poshan-web with hot reload on http://localhost:5173
	cd poshan-web && npm install && npm run dev

api-test: ## Format check, unit and integration tests for the API (needs Docker)
	cd poshan-api && ./gradlew spotlessCheck check

web-test: ## Lint, type check, tests and build for the web app
	cd poshan-web && npm ci && npm run lint && npm run typecheck && npm test -- --run && npm run build

test: api-test web-test ## All backend and frontend checks

e2e: ## Browser tests against the development stack (run make dev-up first)
	cd e2e && npm ci && npm test

sample-data: ## Fill the development stack with sample plans and meals (commercial service; run make dev-up first)
	cd e2e && npm ci && npm run sample-data

docs: ## Render the C4 diagrams to check they parse
	sh docs/c4/render.sh

images: ## Build the three container images locally
	docker build -t poshan-api:local poshan-api
	docker build -t poshan-web:local poshan-web
	docker build -t poshan-keycloak-config:local keycloak
