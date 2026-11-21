cat << 'INNER_EOF' >> /app/applet/app/src/main/java/com/clarityboost/app/domain/manager/CreditManager.kt

    suspend fun deductAdCredit(userId: String): Result<Unit> {
        return deductCredit(userId)
    }
}
INNER_EOF

sed -i -z 's/    }\n}\n\n    suspend fun deductAdCredit/    }\n\n    suspend fun deductAdCredit/g' /app/applet/app/src/main/java/com/clarityboost/app/domain/manager/CreditManager.kt
