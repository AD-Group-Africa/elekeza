FROM node:20-alpine AS build
WORKDIR /app
# NEXT_PUBLIC_API_URL is baked into the browser bundle and Next.js throws on a
# production build without it. Compose passes it as a build arg; without this
# ARG the image build always fails.
ARG NEXT_PUBLIC_API_URL
ENV NEXT_PUBLIC_API_URL=${NEXT_PUBLIC_API_URL} \
    NEXT_TELEMETRY_DISABLED=1
COPY package*.json ./
# --legacy-peer-deps: lockfile was generated with legacy peer resolution
# (vitest@5 vs @types/node@20 via @capacitor/cli tree); same locked versions install.
RUN npm ci --legacy-peer-deps
COPY . .
RUN test -n "$NEXT_PUBLIC_API_URL" || (echo "NEXT_PUBLIC_API_URL build arg is required" >&2; exit 1)
RUN npm run build

FROM node:20-alpine
WORKDIR /app
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1
COPY --from=build --chown=node:node /app/.next ./.next
COPY --from=build --chown=node:node /app/node_modules ./node_modules
COPY --from=build --chown=node:node /app/package.json ./package.json
COPY --from=build --chown=node:node /app/public ./public
USER node
EXPOSE 3000
CMD ["npm", "start"]
