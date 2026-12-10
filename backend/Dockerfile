FROM golang:1.22-alpine AS builder
WORKDIR /app
COPY go.mod go.sum ./
RUN go mod download
COPY . .
RUN CGO_ENABLED=0 GOOS=linux go build -ldflags="-s -w" -o /roomcare-api ./cmd/api

FROM alpine:3.20
RUN apk add --no-cache ca-certificates tzdata
COPY --from=builder /roomcare-api /usr/local/bin/roomcare-api
RUN mkdir -p /var/lib/roomcare/apk
EXPOSE 8080
ENTRYPOINT ["/usr/local/bin/roomcare-api"]
