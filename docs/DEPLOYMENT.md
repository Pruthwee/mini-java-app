# Deployment Guide: mini-java

## Overview

mini-java is a Java 11 application built with Maven. It is a plain Java application (not a Spring Boot application, despite the `spring-boot-starter-web` dependency on the classpath) that starts a `ServerSocket` on port 8080 and a health check HTTP endpoint on port 8081. The application's own work completes after start-up, and the health check endpoint's server keeps the process running.

## Prerequisites and System Requirements

### Local Development (Docker Compose)

- Docker 20.10 or later
- Docker Compose 1.29 or later

### AWS EKS Deployment

- AWS CLI 2
- kubectl 1.24 or later
- eksctl (optional, for cluster creation)
- IAM permissions for ECR, EKS, and Secrets Manager

## Local Setup with Docker Compose

1. Clone the repository.
2. Set the required environment variables:

```bash
export DB_HOST=localhost
export DB_PORT=3306
export DB_NAME=mini_app_db
export DB_USERNAME=root
export DB_PASSWORD=your_db_password
export REDIS_HOST=127.0.0.1
export REDIS_PORT=6379
export REDIS_PASSWORD=your_redis_password
export EXTERNAL_API_URL=http://api.example.com:8080/v1
export PAYMENT_SERVICE_URL=https://payment.internal.company.com/process
```

3. Build and start the application:

```bash
docker-compose up --build
```

4. The application will be available on:
   - Application: `http://localhost:8080`
   - Health check: `http://localhost:8081/health`

## Building and Pushing the Container Image

### Using the Shell Script (Linux/macOS)

```bash
./scripts/build-push.sh
```

The script will prompt for:
1. AWS region
2. ECR repository name (defaults to `mini-java`)
3. Image tag (defaults to `latest`)

It will then:
- Log in to AWS ECR
- Create the ECR repository if it does not exist
- Build the Docker image
- Push the image to ECR

### Using the Batch Script (Windows)

```bash
scripts\build-push.bat
```

Same prompts and flow as the shell script.

## Deploying to AWS EKS

### EKS Cluster Setup

1. Create an EKS cluster (if you do not have one):

```bash
eksctl create cluster --name mini-java-cluster --region us-east-1 --nodegroup-name mini-java-nodes --node-type t3.medium --nodes 2 --nodes-max 4
```

2. Configure kubectl to use the cluster:

```bash
aws eks update-kubeconfig --region us-east-1 --name mini-java-cluster
```

### Deployment Walkthrough

The deployment consists of the following Kubernetes manifests in the `kubernetes/` directory:

1. **namespace.yaml**: Creates the `mini-java` namespace.
2. **configmap.yaml**: Contains non-secret configuration (paths, host names, ports).
3. **deployment.yaml**: Defines the Deployment with 2 replicas, container image, environment variables, resource limits, liveness/readiness probes, and volume mounts.
4. **service.yaml**: Exposes the application on port 80 (ClusterIP).
5. **ingress.yaml**: Creates an AWS ALB ingress for external access on `mini-java.example.com`.

### Deploy Using the Shell Script (Linux/macOS)

```bash
./scripts/deploy-image.sh
```

The script will prompt for:
1. AWS region
2. EKS cluster name
3. Full image URI (from the build-push step)
4. Non-secret environment variables (DB_HOST, DB_PORT, etc.)
5. Secret values (DB_USERNAME, DB_PASSWORD, etc.) — entered without echoing

The script will:
- Configure kubectl for the EKS cluster
- Create the Kubernetes Secret with credentials
- Replace placeholders in all manifests
- Apply namespace, ConfigMap, Deployment, Service, and Ingress
- Wait for the deployment to be ready
- Display the application URL

### Deploy Using the Batch Script (Windows)

```bash
scripts\deploy-image.bat
```

Same prompts and flow as the shell script.

## Configuration Management

### Environment Variables

The application reads the following environment variables:

| Variable | Description | Default |
|---|---|---|
| `CONFIG_PATH` | Path to the configuration file | `/app/config/app.properties` |
| `LOG_PATH` | Path to the log file | `/app/logs/mini-app.log` |
| `DB_HOST` | Database host | `localhost` |
| `DB_PORT` | Database port | `3306` |
| `DB_NAME` | Database name | `mini_app_db` |
| `REDIS_HOST` | Redis host | `127.0.0.1` |
| `REDIS_PORT` | Redis port | `6379` |

### Kubernetes Configuration

- Non-secret configuration is stored in a **ConfigMap** (`mini-java-config`).
- Secret values (database password, Redis password, JWT secret, etc.) are stored in a **Kubernetes Secret** (`mini-java-secrets`) and injected as environment variables via `secretKeyRef`.

### Security Considerations

- **No hardcoded credentials**: All credentials are injected via Kubernetes Secrets or environment variables.
- **Non-root user**: The container runs as a non-root user (`appuser`) for security.
- **ConfigMap for non-secret config**: Non-secret configuration is stored in a ConfigMap and mounted as environment variables.
- **Secrets management**: Credentials are never stored in the container image or in the Kubernetes manifests as plain text.

## Troubleshooting

### Pod Failures

1. Check pod status:
   ```bash
   kubectl get pods -n mini-java
   ```
2. Check pod logs:
   ```bash
   kubectl logs <pod-name> -n mini-java
   ```
3. Describe the pod for events:
   ```bash
   kubectl describe pod <pod-name> -n mini-java
   ```

### Service Issues

1. Verify the service is running:
   ```bash
   kubectl get svc -n mini-java
   ```
2. Test connectivity from within a pod:
   ```bash
   kubectl exec -it <pod-name> -n mini-java -- curl -s http://localhost:8081/health
   ```

### Ingress Problems

1. Check the ingress status:
   ```bash
   kubectl get ingress -n mini-java
   ```
2. Verify the ALB was created:
   ```bash
   kubectl describe ingress mini-java-ingress -n mini-java
   ```
3. Check the AWS Load Balancer Controller logs:
   ```bash
   kubectl logs -n kube-system -l app.kubernetes.io/name=aws-load-balancer-controller
   ```

## Scaling and Management

### Horizontal Pod Autoscaler (HPA)

To enable auto-scaling based on CPU utilization:

```bash
kubectl autoscale deployment mini-java --cpu-percent=70 --min=2 --max=10 -n mini-java
```

### Rolling Updates

To update the application with a new image:

```bash
kubectl set image deployment/mini-java mini-java=123456789012.dkr.ecr.us-east-1.amazonaws.com/mini-java:new-tag -n mini-java
```

Monitor the rollout:

```bash
kubectl rollout status deployment/mini-java -n mini-java
```

### Rollbacks

To rollback to the previous revision:

```bash
kubectl rollout undo deployment/mini-java -n mini-java
```

To rollback to a specific revision:

```bash
kubectl rollout undo deployment/mini-java --to-revision=2 -n mini-java
```

## Java Notes

### JVM Settings

The application runs with the following JVM settings (configured via `JAVA_OPTS`):

- `-Xmx512m`: Maximum heap size of 512 MB
- `-Xms256m`: Initial heap size of 256 MB
- `-XX:+UseContainerSupport`: Enables container-aware JVM behavior
- `-XX:MaxRAMPercentage=75.0`: Uses up to 75% of the container's memory limit for the heap

These settings are tuned for the container's resource limits (512 Mi request, 1 Gi limit).

### Health Check Endpoint

The application exposes a health check endpoint at `http://<host>:8081/health` that returns `{"status":"UP"}` with HTTP 200. The Kubernetes liveness and readiness probes use this endpoint:

- **Liveness probe**: Checked every 10 seconds after an initial 30-second delay
- **Readiness probe**: Checked every 5 seconds after an initial 10-second delay

### Application Ports

- **8080**: Application's main `ServerSocket` port
- **8081**: Health check HTTP endpoint port

### Application Lifecycle

The application's own work completes after start-up (the `main` method's simulated server runs for 1 second). The health check endpoint's HTTP server keeps the process running indefinitely, so the container stays alive for Kubernetes health checks.
