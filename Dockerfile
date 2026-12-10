FROM oven/bun:1
WORKDIR /app

# Install ffmpeg for MKV/HEVC/torrent audio-video remuxing and ca-certificates for HTTPS scrapers
RUN apt-get update && \
    apt-get install -y --no-install-recommends ffmpeg ca-certificates && \
    rm -rf /var/lib/apt/lists/*

# Install dependencies
COPY package.json bun.lock* ./
RUN bun install

# Copy all source files
COPY . .

# Build the Vite frontend into dist/
RUN bun run build

# Expose port and start full-stack server.ts in production mode
EXPOSE 3000
ENV NODE_ENV=production
CMD ["bun", "run", "server.ts"]
