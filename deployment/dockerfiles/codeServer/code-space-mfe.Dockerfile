FROM node:26.15.1 as base
RUN npm install -g yarn@1.22.22

# Building the frontend
WORKDIR /usr/src/packages/code-space-mfe

COPY . .
RUN yarn

RUN yarn build:docker

#use non-root nginx
FROM bitnami/nginx:latest
WORKDIR /usr/share/nginx/html
USER 0
RUN rm -rf /usr/share/nginx/html/*
COPY --from=base /usr/src/packages/code-space-mfe/dist .
COPY nginx.conf /opt/bitnami/nginx/conf/nginx.conf
RUN chmod -R g+rwX /usr/share/nginx/html
EXPOSE 8087
USER 1001