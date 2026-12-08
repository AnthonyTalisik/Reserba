package com.example.reserba.data

import android.util.Log
import com.example.reserba.model.AccountStatus
import com.example.reserba.model.AppNotification
import com.example.reserba.model.Reservation
import com.example.reserba.model.Role
import com.example.reserba.model.Room
import com.example.reserba.model.RoomBlock
import com.example.reserba.model.User
import com.example.reserba.util.PasswordUtils
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

object FirebaseRepository {

    private const val TAG = "FirebaseRepository"
    private const val COLLECTION_USERS = "users"
    private const val COLLECTION_ROOMS = "rooms"
    private const val COLLECTION_RESERVATIONS = "reservations"
    private const val COLLECTION_BLOCKS = "blocks"
    private const val COLLECTION_NOTIFICATIONS = "notifications"

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    /**
     * Seeds initial user credentials, rooms, reservations, blocks, and notifications
     * into Firebase Cloud Firestore if the database is currently empty.
     */
    suspend fun seedInitialCredentialsIfNeeded() {
        try {
            // Seed Users if empty
            val userSnapshot = db.collection(COLLECTION_USERS).get().await()
            if (userSnapshot.isEmpty) {
                Log.d(TAG, "Seeding demo users into Firebase database...")
                val seedUsers = listOf(
                    User(uid = "u_admin", firstName = "Room", lastName = "Administrator", email = "admin@reserba.edu", password = PasswordUtils.hash("admin123"), role = Role.ADMIN, idNumber = "ADMIN-001", organization = "Facilities Office", accountStatus = AccountStatus.ACTIVE),
                    User(uid = "u_admin2", firstName = "Assistant", lastName = "Administrator", email = "admin2@reserba.edu", password = PasswordUtils.hash("admin123"), role = Role.ADMIN, idNumber = "ADMIN-002", organization = "Facilities Office", accountStatus = AccountStatus.ACTIVE),
                    User(uid = "u_student", firstName = "Maria", lastName = "Santos", email = "student@school.edu", password = PasswordUtils.hash("123456"), role = Role.STUDENT, idNumber = "24-0124", organization = "CS Society", accountStatus = AccountStatus.ACTIVE),
                    User(uid = "u_faculty", firstName = "Prof.", lastName = "Reyes", email = "faculty@school.edu", password = PasswordUtils.hash("123456"), role = Role.FACULTY, idNumber = "F-1020", organization = "Computer Studies Dept.", accountStatus = AccountStatus.ACTIVE),
                    User(uid = "u_p1", firstName = "Juan", middleName = "D.", lastName = "Cruz", email = "juan@school.edu", password = PasswordUtils.hash("123456"), role = Role.STUDENT, idNumber = "24-0311", organization = "Student Council", accountStatus = AccountStatus.PENDING),
                    User(uid = "u_p2", firstName = "Ana", lastName = "Lopez", email = "ana@school.edu", password = PasswordUtils.hash("123456"), role = Role.STUDENT, idNumber = "23-1180", organization = "BSIT 3", accountStatus = AccountStatus.PENDING)
                )
                for (u in seedUsers) {
                    db.collection(COLLECTION_USERS).document(u.uid).set(u).await()
                }
            } else {
                // Ensure default Admin accounts exist in Firebase Firestore even if deleted
                val admin1Doc = db.collection(COLLECTION_USERS).document("u_admin").get().await()
                if (!admin1Doc.exists()) {
                    Log.d(TAG, "Restoring default Admin 1 account in Firebase...")
                    val admin1 = User(uid = "u_admin", firstName = "Room", lastName = "Administrator", email = "admin@reserba.edu", password = PasswordUtils.hash("admin123"), role = Role.ADMIN, idNumber = "ADMIN-001", organization = "Facilities Office", accountStatus = AccountStatus.ACTIVE)
                    db.collection(COLLECTION_USERS).document(admin1.uid).set(admin1).await()
                }

                val admin2Doc = db.collection(COLLECTION_USERS).document("u_admin2").get().await()
                if (!admin2Doc.exists()) {
                    Log.d(TAG, "Restoring default Admin 2 account in Firebase...")
                    val admin2 = User(uid = "u_admin2", firstName = "Assistant", lastName = "Administrator", email = "admin2@reserba.edu", password = PasswordUtils.hash("admin123"), role = Role.ADMIN, idNumber = "ADMIN-002", organization = "Facilities Office", accountStatus = AccountStatus.ACTIVE)
                    db.collection(COLLECTION_USERS).document(admin2.uid).set(admin2).await()
                }
            }

            // Seed Rooms if empty
            val roomSnapshot = db.collection(COLLECTION_ROOMS).get().await()
            if (roomSnapshot.isEmpty) {
                Log.d(TAG, "Seeding demo rooms into Firebase database...")
                for (r in MockData.rooms) {
                    db.collection(COLLECTION_ROOMS).document(r.roomId).set(r).await()
                }
            }

            // Seed Reservations if empty
            val resSnapshot = db.collection(COLLECTION_RESERVATIONS).get().await()
            if (resSnapshot.isEmpty) {
                Log.d(TAG, "Seeding demo reservations into Firebase database...")
                for (res in MockData.reservations) {
                    db.collection(COLLECTION_RESERVATIONS).document(res.reservationId).set(res).await()
                }
            }

            // Seed Blocks if empty
            val blockSnapshot = db.collection(COLLECTION_BLOCKS).get().await()
            if (blockSnapshot.isEmpty) {
                Log.d(TAG, "Seeding demo blocks into Firebase database...")
                for (b in MockData.blocks) {
                    db.collection(COLLECTION_BLOCKS).document(b.blockId).set(b).await()
                }
            }

            // Seed Notifications if empty
            val notifSnapshot = db.collection(COLLECTION_NOTIFICATIONS).get().await()
            if (notifSnapshot.isEmpty) {
                Log.d(TAG, "Seeding demo notifications into Firebase database...")
                for (n in MockData.notifications) {
                    db.collection(COLLECTION_NOTIFICATIONS).document(n.notificationId).set(n).await()
                }
            }

            // Always sync remote Firebase collections to MockData memory cache
            syncAllFromFirebase()

            Log.d(TAG, "Successfully seeded and synchronized all collections with Firebase database.")
        } catch (e: Exception) {
            Log.e(TAG, "Error seeding Firebase database, falling back to local seed", e)
        }
    }

    /**
     * Authenticate user by checking credentials stored directly inside Firebase Firestore.
     */
    suspend fun login(email: String, password: String): LoginResult {
        return try {
            val trimmedEmail = email.trim()
            val querySnapshot = db.collection(COLLECTION_USERS)
                .whereEqualTo("email", trimmedEmail)
                .get()
                .await()

            if (querySnapshot.isEmpty) {
                return MockData.login(email, password)
            }

            val userDoc = querySnapshot.documents.first()
            val user = userDoc.toObject(User::class.java)
                ?: return LoginResult(null, "Error parsing user credentials from database.")

            if (!PasswordUtils.verify(password, user.password)) {
                return LoginResult(null, "Incorrect password.")
            }

            when (user.accountStatus) {
                AccountStatus.PENDING ->
                    LoginResult(null, "Your account is still waiting for administrator verification.")
                AccountStatus.REJECTED -> {
                    val why = if (user.adminRemarks.isBlank()) "" else " Reason: ${user.adminRemarks}."
                    LoginResult(null, "Your registration was rejected.$why Please register again with corrected information.")
                }
                AccountStatus.ACTIVE -> {
                    MockData.currentUser = user
                    val idx = MockData.users.indexOfFirst { it.uid == user.uid }
                    if (idx >= 0) MockData.users[idx] = user else MockData.users.add(user)
                    LoginResult(user, null)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase login failed, trying local fallback", e)
            MockData.login(email, password)
        }
    }

    /**
     * Register a new user and save their hashed credentials into Firebase database with PENDING status.
     */
    suspend fun register(
        firstName: String, middleName: String, lastName: String,
        idNumber: String, organization: String, email: String,
        password: String, role: Role, contactNumber: String = ""
    ): String? {
        if (role == Role.ADMIN) return "Administrator accounts cannot be self-registered."

        return try {
            val trimmedEmail = email.trim()
            val trimmedId = idNumber.trim()

            val emailCheck = db.collection(COLLECTION_USERS)
                .whereEqualTo("email", trimmedEmail)
                .get()
                .await()

            val existingUsers = emailCheck.documents.mapNotNull { it.toObject(User::class.java) }
            val activeOrPendingEmail = existingUsers.any { it.accountStatus != AccountStatus.REJECTED }
            if (activeOrPendingEmail) return "That email is already registered."

            val idCheck = db.collection(COLLECTION_USERS)
                .whereEqualTo("idNumber", trimmedId)
                .get()
                .await()
            val existingIdUsers = idCheck.documents.mapNotNull { it.toObject(User::class.java) }
            val activeOrPendingId = existingIdUsers.any { it.accountStatus != AccountStatus.REJECTED }
            if (activeOrPendingId) return "That ID number is already linked to another account."

            existingUsers.filter { it.accountStatus == AccountStatus.REJECTED }.forEach {
                db.collection(COLLECTION_USERS).document(it.uid).delete().await()
            }
            existingIdUsers.filter { it.accountStatus == AccountStatus.REJECTED }.forEach {
                db.collection(COLLECTION_USERS).document(it.uid).delete().await()
            }

            val newUid = MockData.nextId("u")
            val hashedPassword = PasswordUtils.hash(password)
            val user = User(
                uid = newUid,
                firstName = firstName.trim(),
                middleName = middleName.trim(),
                lastName = lastName.trim(),
                email = trimmedEmail,
                password = hashedPassword,
                role = role,
                idNumber = trimmedId,
                organization = organization.trim(),
                contactNumber = contactNumber.trim(),
                accountStatus = AccountStatus.PENDING
            )

            db.collection(COLLECTION_USERS).document(newUid).set(user).await()

            MockData.users.removeAll {
                it.accountStatus == AccountStatus.REJECTED &&
                        (it.email.equals(trimmedEmail, true) || it.idNumber.equals(trimmedId, true))
            }
            MockData.users.add(user)

            null
        } catch (e: Exception) {
            Log.w(TAG, "Firebase register failed, using local fallback", e)
            MockData.register(firstName, middleName, lastName, idNumber, organization, email, password, role)
        }
    }

    /**
     * Sync all 5 collections (users, rooms, reservations, blocks, notifications) from Firebase.
     */
    suspend fun syncAllFromFirebase() {
        syncUsersFromFirebase()
        syncRoomsFromFirebase()
        syncReservationsFromFirebase()
        syncBlocksFromFirebase()
        syncNotificationsFromFirebase()
    }

    suspend fun syncUsersFromFirebase(): List<User> {
        return try {
            val snapshot = db.collection(COLLECTION_USERS).get().await()
            val fetched = snapshot.documents.mapNotNull { doc ->
                val obj = doc.toObject(User::class.java)
                if (obj != null) {
                    if (obj.uid.isBlank()) obj.copy(uid = doc.id) else obj
                } else null
            }
            if (fetched.isNotEmpty()) {
                MockData.users.clear()
                MockData.users.addAll(fetched)
            }
            fetched
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync users from Firebase", e)
            MockData.users
        }
    }

    suspend fun syncRoomsFromFirebase(): List<Room> {
        return try {
            val snapshot = db.collection(COLLECTION_ROOMS).get().await()
            val fetched = snapshot.documents.mapNotNull { doc ->
                val obj = doc.toObject(Room::class.java)
                if (obj != null) {
                    if (obj.roomId.isBlank()) obj.copy(roomId = doc.id) else obj
                } else null
            }
            if (fetched.isNotEmpty()) {
                MockData.rooms.clear()
                MockData.rooms.addAll(fetched)
            }
            fetched
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync rooms from Firebase", e)
            MockData.rooms
        }
    }

    suspend fun syncReservationsFromFirebase(): List<Reservation> {
        return try {
            val snapshot = db.collection(COLLECTION_RESERVATIONS).get().await()
            val fetched = snapshot.documents.mapNotNull { doc ->
                val obj = doc.toObject(Reservation::class.java)
                if (obj != null) {
                    if (obj.reservationId.isBlank()) obj.copy(reservationId = doc.id) else obj
                } else null
            }
            if (fetched.isNotEmpty()) {
                MockData.reservations.clear()
                MockData.reservations.addAll(fetched)
            }
            fetched
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync reservations from Firebase", e)
            MockData.reservations
        }
    }

    suspend fun syncBlocksFromFirebase(): List<RoomBlock> {
        return try {
            val snapshot = db.collection(COLLECTION_BLOCKS).get().await()
            val fetched = snapshot.documents.mapNotNull { doc ->
                val obj = doc.toObject(RoomBlock::class.java)
                if (obj != null) {
                    if (obj.blockId.isBlank()) obj.copy(blockId = doc.id) else obj
                } else null
            }
            if (fetched.isNotEmpty()) {
                MockData.blocks.clear()
                MockData.blocks.addAll(fetched)
            }
            fetched
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync blocks from Firebase", e)
            MockData.blocks
        }
    }

    suspend fun syncNotificationsFromFirebase(): List<AppNotification> {
        return try {
            val snapshot = db.collection(COLLECTION_NOTIFICATIONS).get().await()
            val fetched = snapshot.documents.mapNotNull { doc ->
                val obj = doc.toObject(AppNotification::class.java)
                if (obj != null) {
                    if (obj.notificationId.isBlank()) obj.copy(notificationId = doc.id) else obj
                } else null
            }
            if (fetched.isNotEmpty()) {
                MockData.notifications.clear()
                MockData.notifications.addAll(fetched)
            }
            fetched
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync notifications from Firebase", e)
            MockData.notifications
        }
    }

    /**
     * Save/Update operations to sync live changes to Firebase database.
     */
    suspend fun updateUserStatus(uid: String, status: AccountStatus, remarks: String = "", verifiedBy: String = "") {
        try {
            db.collection(COLLECTION_USERS).document(uid)
                .update(
                    mapOf(
                        "accountStatus" to status.name,
                        "adminRemarks" to remarks,
                        "verifiedBy" to verifiedBy
                    )
                ).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update user status in Firebase", e)
        }
    }

    suspend fun saveUser(user: User) {
        try {
            db.collection(COLLECTION_USERS).document(user.uid).set(user).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save user to Firebase", e)
        }
    }

    suspend fun saveRoom(room: Room) {
        try {
            db.collection(COLLECTION_ROOMS).document(room.roomId).set(room).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save room to Firebase", e)
        }
    }

    suspend fun saveReservation(reservation: Reservation) {
        try {
            db.collection(COLLECTION_RESERVATIONS).document(reservation.reservationId).set(reservation).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save reservation to Firebase", e)
        }
    }

    suspend fun saveBlock(block: RoomBlock) {
        try {
            db.collection(COLLECTION_BLOCKS).document(block.blockId).set(block).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save block to Firebase", e)
        }
    }

    suspend fun saveNotification(notification: AppNotification) {
        try {
            db.collection(COLLECTION_NOTIFICATIONS).document(notification.notificationId).set(notification).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save notification to Firebase", e)
        }
    }
}
