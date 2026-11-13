# syntax=docker/dockerfile:1
FROM node:25-alpine AS build
WORKDIR /workspace
COPY package.json package-lock.json .npmrc ./
RUN npm ci
COPY . .
# Shown in the footer. Supplied by the release pipeline; "dev" for any other build.
ARG VERSION=dev
ENV VITE_APP_VERSION=$VERSION
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.31-alpine
# Pick up security fixes published after the base image was built.
USER root
RUN apk upgrade --no-cache
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/dist /usr/share/nginx/html
USER 101:101
EXPOSE 8080
