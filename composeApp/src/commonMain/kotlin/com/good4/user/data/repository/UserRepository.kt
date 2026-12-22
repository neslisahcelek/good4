package com.good4.user.data.repository

import com.good4.config.data.repository.AppConfigRepository
import com.good4.auth.data.repository.revokeAppleTokenIfNeeded
import com.good4.core.data.repository.FirestoreRepository
import com.good4.core.domain.Error
import com.good4.core.domain.NetworkError
import com.good4.core.domain.Result
import com.good4.core.domain.ValidationError
import com.good4.core.network.callV2Function
import com.good4.core.util.AppEnvironment
import com.good4.core.util.FirebaseBackend
import com.good4.user.User
import com.good4.user.data.dto.UserDto
import com.good4.user.domain.UserRole
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class UserRepository(
    private val firestoreRepository: FirestoreRepository,
    private val configRepository: AppConfigRepository
) {
    private data class CachedUser(val user: User, val fetchedAtMs: Long)
    @kotlin.concurrent.Volatile
    private var userCache: Map<String, CachedUser> = emptyMap()
    @kotlin.concurrent.Volatile
    private var userCacheGeneration: Long = 0L
    private val userCacheTtlMs = 60_000L

    fun invalidateUserCache(userId: String? = null) {
        userCacheGeneration += 1L
        userCache = if (userId == null) emptyMap() else userCache - userId
    }
    suspend fun ensureV2StudentProfile(
        displayName: String? = null,
        university: String? = null,
        userAgreementAccepted: Boolean = false,
        kvkkNoticeAcknowledged: Boolean = false
    ): Result<Unit, Error> {
        return try {
            callV2Function(
                "ensureStudentProfile",
                buildJsonObject {
                    displayName?.takeIf { it.isNotBlank() }?.let { put("displayName", it.trim()) }
                    university?.takeIf { it.isNotBlank() }?.let { put("university", it.trim()) }
                    put("userAgreementAccepted", userAgreementAccepted)
                    put("kvkkNoticeAcknowledged", kvkkNoticeAcknowledged)
                }
            )
            invalidateUserCache()
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(NetworkError(e.message ?: "Öğrenci profili oluşturulamadı"))
        }
    }

    suspend fun recordV2LegalAcknowledgements(): Result<Unit, Error> {
        return try {
            callV2Function(
                "recordLegalAcknowledgements",
                buildJsonObject {
                    put("userAgreementAccepted", true)
                    put("kvkkNoticeAcknowledged", true)
                }
            )
            invalidateUserCache()
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(NetworkError(e.message ?: "Hukuki kayıtlar kaydedilemedi"))
        }
    }

    suspend fun createUser(userId: String, userDto: UserDto): Result<Unit, Error> {
        invalidateUserCache(userId)
        return firestoreRepository.updateDocument("users", userId, userDto)
    }

    suspend fun getUser(userId: String, forceRefresh: Boolean = false): Result<User, Error> {
        val nowMs = Clock.System.now().toEpochMilliseconds()
        if (!forceRefresh) {
            userCache[userId]?.takeIf { nowMs - it.fetchedAtMs < userCacheTtlMs }?.let {
                return Result.Success(it.user)
            }
        }
        val generation = userCacheGeneration
        return when (val result =
            firestoreRepository.getDocument("users", userId, UserDto::class)) {
            is Result.Success -> {
                val user = result.data.toUser(userId)
                if (userCacheGeneration == generation) {
                    userCache = userCache + (userId to CachedUser(user, Clock.System.now().toEpochMilliseconds()))
                }
                Result.Success(user)
            }
            is Result.Error -> result
        }
    }

    suspend fun getUserDto(userId: String): Result<UserDto, Error> {
        return firestoreRepository.getDocument("users", userId, UserDto::class)
    }

    suspend fun updateUser(userId: String, userDto: UserDto): Result<Unit, Error> {
        invalidateUserCache(userId)
        return firestoreRepository.updateDocument("users", userId, userDto)
    }

    suspend fun updateUserProfile(
        userId: String,
        fullName: String,
        phoneNumber: String?,
        university: String? = null,
        faculty: String? = null,
        major: String? = null,
        classYear: String? = null,
        educationLevel: String? = null
    ): Result<Unit, Error> {
        val name = fullName.trim()
        val fields = mutableMapOf<String, Any?>(
            "displayName" to name,
            "fullName" to name
        )
        if (phoneNumber != null) {
            fields["phoneNumber"] = phoneNumber.trim().ifBlank { null }
        }
        if (university != null) {
            fields["university"] = university.trim().ifBlank { null }
        }
        if (faculty != null) {
            fields["faculty"] = faculty.trim().ifBlank { null }
        }
        if (major != null) {
            fields["major"] = major.trim().ifBlank { null }
        }
        if (classYear != null) {
            fields["classYear"] = classYear.trim().ifBlank { null }
        }
        if (educationLevel != null) {
            fields["educationLevel"] = educationLevel.trim().ifBlank { null }
        }
        invalidateUserCache(userId)
        return firestoreRepository.updateFields("users", userId, fields)
    }

    suspend fun updateStudentWeeklyCreditOverride(
        userId: String,
        weeklyCreditOverride: Int?
    ): Result<Unit, Error> {
        return when (val result = getUserDto(userId)) {
            is Result.Success -> {
                val currentUser = result.data
                val role = UserRole.fromValue(currentUser.role)
                if (role != UserRole.STUDENT) {
                    return Result.Error(ValidationError("User is not a student"))
                }

                val syncedCredit = weeklyCreditOverride ?: configRepository.getStudentWeeklyCredit()
                val updatedDto = currentUser.copy(
                    weeklyCreditOverride = weeklyCreditOverride,
                    credit = syncedCredit
                )
                updateUser(userId, updatedDto)
            }

            is Result.Error -> result
        }
    }

    suspend fun updateStudentWeeklyCreditOverrideByIdentifier(
        userId: String?,
        email: String?,
        weeklyCreditOverride: Int?
    ): Result<Unit, Error> {
        val resolvedUserId = when {
            !userId.isNullOrBlank() -> userId
            !email.isNullOrBlank() -> {
                when (val result = resolveUserIdByEmail(email)) {
                    is Result.Success -> result.data
                    is Result.Error -> return result
                }
            }

            else -> return Result.Error(ValidationError("User id or email is required"))
        }

        return updateStudentWeeklyCreditOverride(
            userId = resolvedUserId,
            weeklyCreditOverride = weeklyCreditOverride
        )
    }

    private suspend fun resolveUserIdByEmail(email: String): Result<String, Error> {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) {
            return Result.Error(ValidationError("User not found for provided email"))
        }

        val candidateEmails = buildList {
            add(trimmedEmail)
            val lower = trimmedEmail.lowercase()
            if (lower != trimmedEmail) add(lower)
        }

        candidateEmails.forEach { candidate ->
            when (
                val result = firestoreRepository.queryCollectionWithIds(
                    collectionPath = "users",
                    field = "email",
                    value = candidate,
                    clazz = UserDto::class
                )
            ) {
                is Result.Success -> {
                    val match = result.data.firstOrNull()
                    if (match != null) {
                        return Result.Success(match.id)
                    }
                }

                is Result.Error -> {
                    // Continue with other normalized candidate before returning an error.
                }
            }
        }

        return Result.Error(ValidationError("User not found for provided email"))
    }

    suspend fun deleteUser(userId: String): Result<Unit, Error> {
        invalidateUserCache(userId)
        return firestoreRepository.deleteDocument("users", userId)
    }

    suspend fun deleteAccount(userId: String): Result<Unit, Error> {
        invalidateUserCache(userId)
        if (AppEnvironment.firebaseBackend != FirebaseBackend.V2) return deleteUser(userId)
        return try {
            revokeAppleTokenIfNeeded()
            com.good4.notification.PushSession.detach()
            callV2Function("deleteMyAccount", buildJsonObject {})
            com.good4.campuscats.CampusCatsSession.onDeleteAccount(userId)
            Result.Success(Unit)
        } catch (e: Exception) {
            com.good4.notification.PushSession.detaching = false
            com.good4.notification.PushSignals.refresh()
            Result.Error(NetworkError(e.message ?: "Hesap ve ilişkili veriler silinemedi"))
        }
    }

    suspend fun markUserVerified(userId: String): Result<Unit, Error> {
        return when (val result = getUserDto(userId)) {
            is Result.Success -> {
                val current = result.data
                if (current.verified == true) {
                    Result.Success(Unit)
                } else {
                    updateUser(userId, current.copy(verified = true))
                }
            }

            is Result.Error -> result
        }
    }

    suspend fun decrementUserCredit(userId: String): Result<Unit, Error> {
        return when (val result = getUserDto(userId)) {
            is Result.Success -> {
                val currentCredit = result.data.credit ?: 0
                val updatedCredit = (currentCredit - 1).coerceAtLeast(0)
                val updatedDto = result.data.copy(credit = updatedCredit)
                updateUser(userId, updatedDto)
            }

            is Result.Error -> result
        }
    }

    suspend fun incrementUserCredit(userId: String): Result<Unit, Error> {
        return when (val result = getUserDto(userId)) {
            is Result.Success -> {
                val userDto = result.data
                val role = UserRole.fromValue(userDto.role)
                if (role != UserRole.STUDENT) {
                    return Result.Success(Unit)
                }

                val currentCredit = userDto.credit ?: 0
                val maxCredit = userDto.weeklyCreditOverride
                    ?: configRepository.getStudentWeeklyCredit()
                val updatedCredit = (currentCredit + 1).coerceAtMost(maxCredit)
                val updatedDto = userDto.copy(credit = updatedCredit)
                updateUser(userId, updatedDto)
            }

            is Result.Error -> result
        }
    }

    suspend fun getUserRole(userId: String): Result<UserRole, Error> {
        return when (val result = getUser(userId)) {
            is Result.Success -> Result.Success(result.data.role)
            is Result.Error -> result
        }
    }

    suspend fun getAllUsers(): Result<List<User>, Error> {
        return when (val result =
            firestoreRepository.getCollectionWithIds("users", UserDto::class)) {
            is Result.Success -> {
                val users = result.data.map { it.data.toUser(it.id) }
                Result.Success(users)
            }

            is Result.Error -> result
        }
    }

    suspend fun getUsersByRole(role: UserRole): Result<List<User>, Error> {
        return when (val result = getAllUsers()) {
            is Result.Success -> {
                val filtered = result.data.filter { it.role == role }
                Result.Success(filtered)
            }

            is Result.Error -> result
        }
    }

}

private fun UserDto.toUser(userId: String): User {
    return User(
        id = userId,
        email = email ?: "",
        fullName = displayName ?: fullName ?: "",
        phoneNumber = phoneNumber,
        role = UserRole.fromValue(role),
        verified = status == "active" || verified == true,
        university = university,
        faculty = faculty,
        major = major,
        classYear = classYear,
        educationLevel = educationLevel,
        credit = credit,
        weeklyCreditOverride = weeklyCreditOverride,
        lastCreditResetAt = lastCreditResetAt?.let { Instant.fromEpochSeconds(it) },
        registrationDate = registrationDate?.let { Instant.fromEpochSeconds(it) },
        createdAt = createdAt?.let { Instant.fromEpochSeconds(it) }
    )
}
