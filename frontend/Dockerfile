FROM node:22-alpine AS build
WORKDIR /src
COPY package*.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --include=optional --replace-registry-host=always --no-fund --no-audit --prefer-offline && node -e "import('rolldown').then(() => require('lightningcss'))"
COPY . .
RUN npm run build

FROM nginx:stable-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist /usr/share/nginx/html
