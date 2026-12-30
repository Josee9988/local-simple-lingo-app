.PHONY: run jar installer test-installer test-install-script docs up down logs test test-js dev-db dev-down dev backup autostart autostart-install install-desktop uninstall-desktop

# Use the host's timezone so "today" means your today.
ifndef TZ
TZ := $(shell cat /etc/timezone 2>/dev/null || readlink /etc/localtime | sed 's|.*/zoneinfo/||')
endif
ifneq ($(TZ),)
export TZ
endif

# The commit shown in Settings > About
export BUILD_COMMIT ?= $(shell git rev-parse --verify -q HEAD 2>/dev/null || echo unknown)

DEV := docker compose -p simplelingo-dev -f compose.yaml -f compose.dev.yaml

up:            ## Build and start app + database (restarts automatically with Docker)
	docker compose up -d --build
	@echo "SimpleLingo -> http://localhost:$${SIMPLELINGO_PORT:-65517}"

down:          ## Stop the stack (data is kept in the pgdata volume)
	docker compose down

logs:
	docker compose logs -f app

test:          ## Everything: Java unit, integration and browser tests, and the web app unit tests (Maven runs them too)
	./mvnw verify

test-js:       ## Only the web app unit tests (Vitest)
	npm --prefix frontend test

backup:        ## Dump the whole database (entries, pictures, history) into backups/
	@mkdir -p backups
	@file="backups/simplelingo-$$(date +%F-%H%M).sql"; \
	if docker compose exec -T db pg_dump -U simplelingo simplelingo > "$$file.part" && [ -s "$$file.part" ]; then \
		mv "$$file.part" "$$file" && gzip -f "$$file" && echo "Copia guardada en $$file.gz"; \
	else \
		rm -f "$$file.part"; echo "No se ha podido hacer la copia: ¿está la app en marcha? (make up)" >&2; exit 1; \
	fi

dev-db:        ## A database for development on localhost:5433, apart from the one of the installed app
	$(DEV) up -d --wait db

dev-down:      ## Stop the development database
	$(DEV) down

dev: dev-db    ## Run the app from Maven against the dev database
	SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/simplelingo ./mvnw spring-boot:run

run:           ## Run without Docker: builds the jar and starts it with its own database (needs Java 25)
	./mvnw -q -DskipTests package
	java -jar "$$(ls -t target/simplelingo-*.jar | head -1)"

jar:           ## One jar for every system (java -jar simplelingo.jar), with the database of each
	./mvnw -q -DskipTests -Dall-platforms package
	@ls -lht target/simplelingo-*.jar | head -1

installer:     ## The installer of this system (.deb, .msi or .dmg), with its own Java and database (needs JDK 25, Python with Pillow and, on Windows, WiX 3)
	./scripts/package.sh

test-install-script: ## Try scripts/install.sh against fakes: every system, a corrupt download, an unsupported system
	./scripts/test-install-script.sh

test-installer: ## Linux: build the .deb, unpack it and use it like a person would (start, use, reopen, quit, restart, crash)
	./scripts/test-installer-linux.sh

autostart:     ## Verify the app starts by itself with the machine
	./scripts/autostart.sh --check

autostart-install: ## Also install a systemd unit that runs `docker compose up -d` at boot (asks for sudo)
	./scripts/autostart.sh --install

install-desktop:    ## Daily desktop notification at login (systemd user timer)
	./scripts/install-desktop.sh

uninstall-desktop:
	./scripts/install-desktop.sh --uninstall

docs:          ## Build the demo (the whole app with made-up data) for GitHub Pages into docs/
	npm --prefix frontend ci
	npm --prefix frontend run build:showcase
