FROM node:22-bookworm-slim AS build
WORKDIR /web
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build && mkdir /site && cp -a dist/*/browser/. /site/

FROM nginx:1.28-alpine
COPY --from=build /site/ /usr/share/nginx/html/
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
