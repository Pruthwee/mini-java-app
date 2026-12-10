#!/bin/bash
set -e
set -o pipefail

# Deploy script for mini-java application to AWS EKS
# Usage: ./scripts/deploy-image.sh

PROJECT_NAME="mini-java"
IMAGE_NAME=$(echo "$PROJECT_NAME" | tr '[:upper:]' '[:lower:]' | tr -cs 'a-z0-9' '-' | sed 's/^-*//;s/-*$//')

echo "=== Deploy to AWS EKS: $IMAGE_NAME ==="

# Ask for AWS region
read -p "Enter AWS region (e.g., us-east-1): " AWS_REGION
if [ -z "$AWS_REGION" ]; then
    echo "Error: AWS region is required"
    exit 1
fi

# Ask for EKS cluster name
read -p "Enter EKS cluster name: " CLUSTER_NAME
if [ -z "$CLUSTER_NAME" ]; then
    echo "Error: EKS cluster name is required"
    exit 1
fi

# Ask for image URI
read -p "Enter full image URI (e.g., 123456789012.dkr.ecr.us-east-1.amazonaws.com/mini-java:latest): " IMAGE_URI
if [ -z "$IMAGE_URI" ]; then
    echo "Error: Image URI is required"
    exit 1
fi

# Configure kubectl for the EKS cluster
echo "=== Configuring kubectl for EKS cluster ==="
aws eks update-kubeconfig --region "$AWS_REGION" --name "$CLUSTER_NAME"

# Verify cluster connectivity
echo "=== Verifying cluster connectivity ==="
kubectl cluster-info || exit 1

# Ask for environment variable values
echo ""
echo "=== Enter environment variable values ==="
echo "Press Enter to skip a variable (it will use the default from the ConfigMap)."

read -p "Enter value for DB_HOST (or press Enter to skip): " DB_HOST
read -p "Enter value for DB_PORT (or press Enter to skip): " DB_PORT
read -p "Enter value for DB_NAME (or press Enter to skip): " DB_NAME
read -p "Enter value for REDIS_HOST (or press Enter to skip): " REDIS_HOST
read -p "Enter value for REDIS_PORT (or press Enter to skip): " REDIS_PORT
read -p "Enter value for EXTERNAL_API_URL (or press Enter to skip): " EXTERNAL_API_URL
read -p "Enter value for PAYMENT_SERVICE_URL (or press Enter to skip): " PAYMENT_SERVICE_URL

# Ask for credential values (without echoing)
echo ""
echo "=== Enter credential values (not echoed) ==="

read -s -p "Enter DB_USERNAME: " DB_USERNAME
echo ""
read -s -p "Enter DB_PASSWORD: " DB_PASSWORD
echo ""
read -s -p "Enter REDIS_PASSWORD: " REDIS_PASSWORD
echo ""
read -s -p "Enter EXTERNAL_API_KEY: " EXTERNAL_API_KEY
echo ""
read -s -p "Enter PAYMENT_SERVICE_USERNAME: " PAYMENT_SERVICE_USERNAME
echo ""
read -s -p "Enter PAYMENT_SERVICE_PASSWORD: " PAYMENT_SERVICE_PASSWORD
echo ""
read -s -p "Enter SECURITY_JWT_SECRET: " SECURITY_JWT_SECRET
echo ""
read -s -p "Enter SECURITY_ADMIN_USERNAME: " SECURITY_ADMIN_USERNAME
echo ""
read -s -p "Enter SECURITY_ADMIN_PASSWORD: " SECURITY_ADMIN_PASSWORD
echo ""
read -s -p "Enter SECURITY_ENCRYPTION_KEY: " SECURITY_ENCRYPTION_KEY
echo ""
read -s -p "Enter MONITORING_USERNAME: " MONITORING_USERNAME
echo ""
read -s -p "Enter MONITORING_PASSWORD: " MONITORING_PASSWORD
echo ""
read -s -p "Enter MESSAGING_RABBITMQ_USERNAME: " MESSAGING_RABBITMQ_USERNAME
echo ""
read -s -p "Enter MESSAGING_RABBITMQ_PASSWORD: " MESSAGING_RABBITMQ_PASSWORD
echo ""

# Create or update the Secret with credentials
echo ""
echo "=== Creating Kubernetes Secret ==="
kubectl create secret generic "${IMAGE_NAME}-secrets" \
    -n "$IMAGE_NAME" \
    --from-literal=db-username="$DB_USERNAME" \
    --from-literal=db-password="$DB_PASSWORD" \
    --from-literal=redis-password="$REDIS_PASSWORD" \
    --from-literal=external-api-key="$EXTERNAL_API_KEY" \
    --from-literal=payment-username="$PAYMENT_SERVICE_USERNAME" \
    --from-literal=payment-password="$PAYMENT_SERVICE_PASSWORD" \
    --from-literal=jwt-secret="$SECURITY_JWT_SECRET" \
    --from-literal=admin-username="$SECURITY_ADMIN_USERNAME" \
    --from-literal=admin-password="$SECURITY_ADMIN_PASSWORD" \
    --from-literal=encryption-key="$SECURITY_ENCRYPTION_KEY" \
    --from-literal=monitoring-username="$MONITORING_USERNAME" \
    --from-literal=monitoring-password="$MONITORING_PASSWORD" \
    --from-literal=rabbitmq-username="$MESSAGING_RABBITMQ_USERNAME" \
    --from-literal=rabbitmq-password="$MESSAGING_RABBITMQ_PASSWORD" \
    --dry-run=client -o yaml | kubectl apply -f -

# Replace placeholders in all kubernetes manifests
echo "=== Replacing placeholders ==="
for file in kubernetes/namespace.yaml kubernetes/configmap.yaml kubernetes/deployment.yaml kubernetes/service.yaml kubernetes/ingress.yaml; do
    sed -i.bak 's|{{NAMESPACE}}|'"$IMAGE_NAME"'|g' "$file"
done
sed -i.bak 's|{{IMAGE_URI}}|'"$IMAGE_URI"'|g' kubernetes/deployment.yaml

# Replace environment variable placeholders if values were provided
for var_name in DB_HOST DB_PORT DB_NAME REDIS_HOST REDIS_PORT EXTERNAL_API_URL PAYMENT_SERVICE_URL; do
    var_value="${!var_name}"
    if [ -n "$var_value" ]; then
        for file in kubernetes/configmap.yaml kubernetes/deployment.yaml; do
            sed -i.bak 's|{{'"$var_name"'}}|'"$var_value"'|g' "$file"
        done
    fi
done

# Remove backup files created by sed
rm -f kubernetes/namespace.yaml.bak kubernetes/configmap.yaml.bak kubernetes/deployment.yaml.bak kubernetes/service.yaml.bak kubernetes/ingress.yaml.bak

# Apply namespace
echo "=== Applying namespace ==="
kubectl apply -f kubernetes/namespace.yaml

# Apply configmap
echo "=== Applying ConfigMap ==="
kubectl apply -f kubernetes/configmap.yaml

# Apply deployment
echo "=== Applying deployment ==="
kubectl apply -f kubernetes/deployment.yaml

# Apply service
echo "=== Applying service ==="
kubectl apply -f kubernetes/service.yaml

# Apply ingress
echo "=== Applying ingress ==="
kubectl apply -f kubernetes/ingress.yaml

# Wait for deployment to be ready
echo "=== Waiting for deployment to be ready ==="
kubectl rollout status deployment/${IMAGE_NAME} -n ${IMAGE_NAME}

# Show resources
echo "=== Deployment resources ==="
kubectl get pods,svc,ingress -n ${IMAGE_NAME}

# Show application URL
echo ""
echo "=== Application URL ==="
APP_URL=$(kubectl get ingress ${IMAGE_NAME}-ingress -n ${IMAGE_NAME} -o jsonpath='{.status.loadBalancer.ingress[0].hostname}')
if [ -z "$APP_URL" ]; then
    APP_URL=$(kubectl get ingress ${IMAGE_NAME}-ingress -n ${IMAGE_NAME} -o jsonpath='{.status.loadBalancer.ingress[0].ip}')
fi
echo "Application URL: http://${APP_URL}"
echo ""
echo "=== Deployment complete ==="
echo "If the deployment fails, rollback with:"
echo "  kubectl rollout undo deployment/${IMAGE_NAME} -n ${IMAGE_NAME}"
