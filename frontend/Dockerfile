# ---------- 构建阶段 ----------
FROM node:22-alpine AS build
WORKDIR /app
COPY .npmrc package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# ---------- 运行阶段（Nginx 托管静态资源并反向代理 /api 与 /ws） ----------
FROM nginx:1.27-alpine
COPY --from=build /app/dist /usr/share/nginx/html
# 生产 nginx 配置由 docker-compose 挂载到 /etc/nginx/conf.d/default.conf
EXPOSE 80 443
