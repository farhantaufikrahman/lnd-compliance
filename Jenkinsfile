pipeline {
    agent any

    options {
        skipDefaultCheckout()
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '10'))
        timeout(time: 30, unit: 'MINUTES')
    }

    triggers {
        pollSCM('H/3 * * * *')
    }

    environment {
        IMAGE_NAME       = 'lnd-compliance'
        IMAGE_TAG        = "${env.BUILD_NUMBER}"
        STACK            = 'lnd-staging'
        STAGING_HOST     = 'host.docker.internal'
        STAGING_APP_PORT = '8082'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Test') {
            steps {
                sh 'docker build --target test -t ${IMAGE_NAME}:test-${IMAGE_TAG} .'
                sh '''
                    docker rm -f lnd-test-${IMAGE_TAG} >/dev/null 2>&1 || true
                    docker create --name lnd-test-${IMAGE_TAG} ${IMAGE_NAME}:test-${IMAGE_TAG} >/dev/null
                    rm -rf surefire-reports
                    docker cp lnd-test-${IMAGE_TAG}:/workspace/target/surefire-reports ./surefire-reports
                    docker rm lnd-test-${IMAGE_TAG} >/dev/null
                '''
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'surefire-reports/*.xml'
                }
            }
        }

        stage('Build Image') {
            steps {
                sh 'docker build --target runtime -t ${IMAGE_NAME}:${IMAGE_TAG} -t ${IMAGE_NAME}:latest .'
            }
        }

        stage('Deploy Staging') {
            steps {
                withCredentials([string(credentialsId: 'lnd-staging-db-password', variable: 'DB_PASSWORD')]) {
                    sh '''
                        export STACK_NAME=${STACK}
                        export APP_IMAGE_TAG=${IMAGE_TAG}
                        export APP_HOST_PORT=${STAGING_APP_PORT}
                        export DB_HOST_PORT=5438
                        export REDIS_HOST_PORT=6381
                        docker compose -p ${STACK} up -d --no-build --wait --wait-timeout 180
                    '''
                }
            }
        }

        stage('Smoke Test') {
            steps {
                sh '''
                    BASE="http://${STAGING_HOST}:${STAGING_APP_PORT}"
                    curl -fsS "${BASE}/actuator/health" | grep -q '"status":"UP"'
                    curl -fsS -X POST "${BASE}/api/auth/login" \
                         -H 'Content-Type: application/json' \
                         -d '{"nip":"EMP001","password":"Password123!"}' | grep -q '"token"'
                    echo "Smoke test passed against ${BASE} (image ${IMAGE_NAME}:${IMAGE_TAG})"
                '''
            }
        }
    }

    post {
        failure {
            sh 'docker compose -p ${STACK} logs --tail 100 app || true'
        }
        always {
            sh 'docker rmi ${IMAGE_NAME}:test-${IMAGE_TAG} >/dev/null 2>&1 || true'
            sh 'docker image prune -f >/dev/null 2>&1 || true'
        }
    }
}