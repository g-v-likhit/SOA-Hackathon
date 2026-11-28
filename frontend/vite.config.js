import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      "/api": "http://localhost:8080",
      "/auth": "http://localhost:8086",
      "/_health/auth": {
        target: "http://localhost:8086",
        rewrite: (path) => path.replace(/^\/_health\/auth/, "/actuator/health"),
      },
      "/_health": "http://localhost:8080",
      "/actuator": "http://localhost:8080",
      "/patient-api": {
        target: "http://localhost:8082",
        rewrite: (path) => path.replace(/^\/patient-api/, "/api"),
      },
      "/appointment-api": {
        target: "http://localhost:8080",
        rewrite: (path) => path.replace(/^\/appointment-api/, "/api"),
      },
      "/prescription-api": {
        target: "http://localhost:8080",
        rewrite: (path) => path.replace(/^\/prescription-api/, "/api"),
      },
      "/eureka": {
        target: "http://localhost:8761",
        rewrite: (path) => path.replace(/^\/eureka/, "/eureka"),
      },
    },
  },
});
