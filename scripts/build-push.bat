@echo off
setlocal enabledelayedexpansion

REM Build and push script for mini-java application to AWS ECR
REM Usage: scripts\build-push.bat

set PROJECT_NAME=mini-java

REM Sanitize image name (lowercase, replace non-alphanumeric with hyphens, trim hyphens)
for /f "usebackq delims=" %%i in (`powershell -command "$p='%PROJECT_NAME%'; ($p.ToLower() -replace '[^a-z0-9]', '-') -replace '^-+| -+$',''"`) do set IMAGE_NAME=%%i

echo === Build and Push: !IMAGE_NAME! ===

set /p AWS_REGION="Enter AWS region (e.g., us-east-1): "
if "!AWS_REGION!"=="" (
    echo Error: AWS region is required
    exit /b 1
)

set /p ECR_REPO="Enter ECR repository name (or press Enter to use '!IMAGE_NAME!'): "
if "!ECR_REPO!"=="" set ECR_REPO=!IMAGE_NAME!

set /p IMAGE_TAG="Enter image tag (or press Enter for 'latest'): "
if "!IMAGE_TAG!"=="" set IMAGE_TAG=latest

REM Sanitize image tag
for /f "usebackq delims=" %%i in (`powershell -command "('$IMAGE_TAG' -replace '[^a-z0-9.\-]', '-') -replace '^-+| -+$',''"`) do set IMAGE_TAG=%%i

REM Get AWS account ID
for /f "usebackq delims=" %%i in (`aws sts get-caller-identity --query account --output text --region !AWS_REGION!`) do set AWS_ACCOUNT_ID=%%i
set REGISTRY_URL=!AWS_ACCOUNT_ID!.dkr.ecr.!AWS_REGION!.amazonaws.com
set FULL_IMAGE_NAME=!REGISTRY_URL!/!ECR_REPO!:!IMAGE_TAG!

echo Registry: !REGISTRY_URL!
echo Repository: !ECR_REPO!
echo Image tag: !IMAGE_TAG!
echo Full image name: !FULL_IMAGE_NAME!

echo === Logging in to Amazon ECR ===
aws ecr get-login-password --region !AWS_REGION! | docker login --username AWS --password-stdin !REGISTRY_URL!
if !ERRORLEVEL! neq 0 (
    echo ECR login failed
    exit /b 1
)

echo === Checking ECR repository ===
aws ecr describe-repositories --repository-names !ECR_REPO! --region !AWS_REGION! >nul 2>&1
if !ERRORLEVEL! neq 0 (
    echo Creating ECR repository...
    aws ecr create-repository --repository-name !ECR_REPO! --region !AWS_REGION!
    if !ERRORLEVEL! neq 0 (
        echo Failed to create ECR repository
        exit /b 1
    )
)

echo === Building Docker image ===
docker build -f Dockerfile -t !FULL_IMAGE_NAME! .
if !ERRORLEVEL! neq 0 (
    echo Docker build failed
    exit /b 1
)

echo === Pushing Docker image ===
docker push !FULL_IMAGE_NAME!
if !ERRORLEVEL! neq 0 (
    echo Docker push failed
    exit /b 1
)

echo === Build and push complete ===
echo Image: !FULL_IMAGE_NAME!

endlocal
