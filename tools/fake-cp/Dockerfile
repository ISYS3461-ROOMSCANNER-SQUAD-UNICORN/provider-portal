FROM node:24.21.0-alpine
WORKDIR /app
COPY --chown=node:node . .
RUN mkdir -p /app/state && chown node:node /app/state
USER node
EXPOSE 8091
CMD ["node", "server.mjs"]
