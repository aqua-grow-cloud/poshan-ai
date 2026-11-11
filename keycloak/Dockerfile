# Realm configuration as an image, so Compose, CI and the cluster apply the same definition.
FROM adorsys/keycloak-config-cli:6.5.1-26.5.5
COPY realm/ /config/realm/
COPY dev/ /config/dev/
ENV IMPORT_VARSUBSTITUTION_ENABLED=true \
    IMPORT_FILES_LOCATIONS=/config/realm/* \
    KEYCLOAK_AVAILABILITYCHECK_ENABLED=true \
    KEYCLOAK_AVAILABILITYCHECK_TIMEOUT=180s
# The base image already runs unprivileged; state it so scanners and reviewers can see it.
USER 65534:65534
