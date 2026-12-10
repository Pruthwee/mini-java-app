@echo off
setlocal enabledelayedexpansion

REM Deploy script for mini-java application to AWS EKS
REM Usage: scripts\deploy-image.bat

set PROJECT_NAME=mini-java

REM Sanitize image name (lowercase, replace non-alphanumeric with hyphens, trim hyphens)
for /f "usebackq delims=" %%i in (`powershell -command "$p='%PROJECT_NAME%'; ($p.ToLower() -replace '[^a-z0-9]', '-') -replace '^-+| -+$',''"`) do set IMAGE_NAME=%%i

echo === Deploy to AWS EKS: !IMAGE_NAME! ===

set /p AWS_REGION="Enter AWS region (e.g., us-east-1): "
if "!AWS_REGION!"=="" (
    echo Error: AWS region is required
    exit /b 1
)

set /p CLUSTER_NAME="Enter EKS cluster name: "
if "!CLUSTER_NAME!"=="" (
    echo Error: EKS cluster name is required
    exit /b 1
)

set /p IMAGE_URI="Enter full image URI (e.g., 123456789012.dkr.ecr.us-east-1.amazonaws.com/mini-java:latest): "
if "!IMAGE_URI!"=="" (
    echo Error: Image URI is required
    exit /b 1
)

echo === Configuring kubectl for EKS cluster ===
aws eks update-kubeconfig --region !AWS_REGION! --name !CLUSTER_NAME!
if !ERRORLEVEL! neq 0 (
    echo Failed to configure kubectl
    exit /b 1
)

echo === Verifying cluster connectivity ===
kubectl cluster-info
if !ERRORLEVEL! neq 0 (
    echo Failed to connect to cluster
    exit /b 1
)

echo.
echo === Enter environment variable values ===
echo Press Enter to skip a variable (it will use the default from the ConfigMap).

set /p DB_HOST="Enter value for DB_HOST (or press Enter to skip): "
set /p DB_PORT="Enter value for DB_PORT (or press Enter to skip): "
set /p DB_NAME="Enter value for DB_NAME (or press Enter to skip): "
set /p REDIS_HOST="Enter value for REDIS_HOST (or press Enter to skip): "
set /p REDIS_PORT="Enter value for REDIS_PORT (or press Enter to skip): "
set /p EXTERNAL_API_URL="Enter value for EXTERNAL_API_URL (or press Enter to skip): "
set /p PAYMENT_SERVICE_URL="Enter value for PAYMENT_SERVICE_URL (or press Enter to skip): "

echo.
echo === Enter credential values (not echoed) ===

set /p DB_USERNAME="Enter DB_USERNAME: "
set /p DB_PASSWORD="Enter DB_PASSWORD: "
set /p REDIS_PASSWORD="Enter REDIS_PASSWORD: "
set /p EXTERNAL_API_KEY="Enter EXTERNAL_API_KEY: "
set /p PAYMENT_SERVICE_USERNAME="Enter PAYMENT_SERVICE_USERNAME: "
set /p PAYMENT_SERVICE_PASSWORD="Enter PAYMENT_SERVICE_PASSWORD: "
set /p SECURITY_JWT_SECRET="Enter SECURITY_JWT_SECRET: "
set /p SECURITY_ADMIN_USERNAME="Enter SECURITY_ADMIN_USERNAME: "
set /p SECURITY_ADMIN_PASSWORD="Enter SECURITY_ADMIN_PASSWORD: "
set /p SECURITY_ENCRYPTION_KEY="Enter SECURITY_ENCRYPTION_KEY: "
set /p MONITORING_USERNAME="Enter MONITORING_USERNAME: "
set /p MONITORING_PASSWORD="Enter MONITORING_PASSWORD: "
set /p MESSAGING_RABBITMQ_USERNAME="Enter MESSAGING_RABBITMQ_USERNAME: "
set /p MESSAGING_RABBITMQ_PASSWORD="Enter MESSAGING_RABBITMQ_PASSWORD: "

echo.
echo === Creating Kubernetes Secret ===
kubectl create secret generic "!IMAGE_NAME!-secrets" ^
    -n "!IMAGE_NAME!" ^
    --from-literal=db-username="!DB_USERNAME!" ^
    --from-literal=db-password="!DB_PASSWORD!" ^
    --from-literal=redis-password="!REDIS_PASSWORD!" ^
    --from-literal=external-api-key="!EXTERNAL_API_KEY!" ^
    --from-literal=payment-username="!PAYMENT_SERVICE_USERNAME!" ^
    --from-literal=payment-password="!PAYMENT_SERVICE_PASSWORD!" ^
    --from-literal=jwt-secret="!SECURITY_JWT_SECRET!" ^
    --from-literal=admin-username="!SECURITY_ADMIN_USERNAME!" ^
    --from-literal=admin-password="!SECURITY_ADMIN_PASSWORD!" ^
    --from-literal=encryption-key="!SECURITY_ENCRYPTION_KEY!" ^
    --from-literal=monitoring-username="!MONITORING_USERNAME!" ^
    --from-literal=monitoring-password="!MONITORING_PASSWORD!" ^
    --from-literal=rabbitmq-username="!MESSAGING_RABBITMQ_USERNAME!" ^
    --from-literal=rabbitmq-password="!MESSAGING_RABBITMQ_PASSWORD!" ^
    --dry-run=client -o yaml | kubectl apply -f -
if !ERRORLEVEL! neq 0 (
    echo Failed to create Kubernetes Secret
    exit /b 1
)

echo === Replacing placeholders ===
for %%f in (kubernetes\namespace.yaml kubernetes\configmap.yaml kubernetes\deployment.yaml kubernetes\service.yaml kubernetes\ingress.yaml) do (
    powershell -command "(Get-Content '%%f') -replace '{{NAMESPACE}}', '!IMAGE_NAME!' | Set-Content '%%f'"
)
powershell -command "(Get-Content 'kubernetes\deployment.yaml') -replace '{{IMAGE_URI}}', '!IMAGE_URI!' | Set-Content 'kubernetes\deployment.yaml'"

REM Replace environment variable placeholders if values were provided
for %%v in (DB_HOST DB_PORT DB_NAME REDIS_HOST REDIS_PORT EXTERNAL_API_URL PAYMENT_SERVICE_URL) do (
    if defined %%v (
        if not "%%!%%v!"=="" (
            powershell -command "(Get-Content 'kubernetes\configmap.yaml') -replace '{{%%v}}', '%%!%%v!' | Set-Content 'kubernetes\configmap.yaml'"
            powershell -command "(Get-Content 'kubernetes\deployment.yaml') -replace '{{%%v}}', '%%!%%v!' | Set-Content 'kubernetes\deployment.yaml'"
        )
    )
)

echo === Applying namespace ===
kubectl apply -f kubernetes\namespace.yaml
if !ERRORLEVEL! neq 0 (
    echo Failed to apply namespace
    exit /b 1
)

echo === Applying ConfigMap ===
kubectl apply -f kubernetes\configmap.yaml
if !ERRORLEVEL! neq 0 (
    echo Failed to apply ConfigMap
    exit /b 1
)

echo === Applying deployment ===
kubectl apply -f kubernetes\deployment.yaml
if !ERRORLEVEL! neq 0 (
    echo Failed to apply deployment
    exit /b 1
)

echo === Applying service ===
kubectl apply -f kubernetes\service.yaml
if !ERRORLEVEL! neq 0 (
    echo Failed to apply service
    exit /b 1
)

echo === Applying ingress ===
kubectl apply -f kubernetes\ingress.yaml
if !ERRORLEVEL! neq 0 (
    echo Failed to apply ingress
    exit /b 1
)

echo === Waiting for deployment to be ready ===
kubectl rollout status deployment\!IMAGE_NAME! -n !IMAGE_NAME!
if !ERRORLEVEL! neq 0 (
    echo Deployment rollout failed
    exit /b 1
)

echo === Deployment resources ===
kubectl get pods,svc,ingress -n !IMAGE_NAME!

echo.
echo === Application URL ===
for /f "usebackq delims=" %%i in (`kubectl get ingress !IMAGE_NAME!-ingress -n !IMAGE_NAME! -o jsonpath="{.status.loadBalancer.ingress[0].hostname}"`) do set APP_URL=%%i
if "!APP_URL!"=="" (
    for /f "usebackq delims=" %%i in (`kubectl get ingress !IMAGE_NAME!-ingress -n !IMAGE_NAME! -o jsonpath="{.status.loadBalancer.ingress[0].ip}"`) do set APP_URL=%%i
)
echo Application URL: http://!APP_URL!

echo.
echo === Deployment complete ===
echo If the deployment fails, rollback with:
echo   kubectl rollout undo deployment\!IMAGE_NAME! -n !IMAGE_NAME!

endlocal
