# MIAMI RP MOBILE Server Dockerfile (Node.js 22 native SQLite)
# Note: Docker is not installed in the cloud build sandbox; build this on your VPS or PC.
FROM node:22-alpine

WORKDIR /app
COPY DATABASE ./DATABASE
COPY SERVER ./SERVER

WORKDIR /app/SERVER
RUN mkdir -p /app/SERVER/data /app/SERVER/data/backups \
 && chown -R node:node /app

USER node
ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=8080 \
    DB_PATH=/app/SERVER/data/miami_rp.db

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/api/health || exit 1

CMD ["node", "index.js"]
