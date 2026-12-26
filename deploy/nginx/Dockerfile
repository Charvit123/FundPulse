# Serves the pages and forwards /api. The build context is the frontend folder, and "nginx" is this one.
FROM node:24-slim AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
ARG VITE_OPERATOR_NAME
ARG VITE_CONTACT_EMAIL
RUN VITE_API_BASE_URL=/api/v1 npm run build

FROM nginx:stable
RUN rm /etc/nginx/conf.d/default.conf
COPY --from=nginx nginx.conf /etc/nginx/nginx.conf
COPY --from=nginx page-headers.conf proxy.conf /etc/nginx/
COPY --from=nginx templates /etc/nginx/templates
COPY --from=nginx --chmod=755 entrypoint/ /docker-entrypoint.d/
COPY --from=build /build/dist /usr/share/nginx/html
