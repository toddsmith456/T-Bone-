package social.tbone.profile

/** Private, per-owner display metadata. This object is never signed or published. */
data class ProfileOverride(
    val ownerPubkey: String,
    val targetPubkey: String,
    val nickname: String? = null,
    val picturePath: String? = null,
    val updatedAt: Long = 0L,
) {
    val isEmpty: Boolean get() = nickname.isNullOrBlank() && picturePath.isNullOrBlank()
}
