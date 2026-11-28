pipeline {
    agent any

    tools {
        maven 'maven-3'
    }

    options {
        skipDefaultCheckout()
        disableConcurrentBuilds()
    }

    triggers {
        pollSCM('H/5 * * * *')
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build and test') {
            steps {
                sh 'mvn --version'
                sh 'mvn -B -ntp clean verify'
            }
        }
    }

    post {
        always {
            junit testResults: 'target/surefire-reports/TEST-*.xml',
                  allowEmptyResults: currentBuild.currentResult != 'SUCCESS'
        }
        success {
            archiveArtifacts artifacts: 'target/s7hab-backend.jar', fingerprint: true
        }
    }
}
