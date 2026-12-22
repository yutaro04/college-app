package college.hlab.collegeapp.infrastructure.persistence

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * iOS の `KeychainStore` に相当する。セッショントークンなどを Android Keystore の鍵で暗号化して保存する
 */
object SecureStore {
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        prefs = try {
            create(context, key)
        } catch (_: Exception) {
            // 鍵が壊れていた（バックアップからの復元など）ときは作り直す。ログインし直しになる
            context.deleteSharedPreferences(FILE)
            create(context, key)
        }
    }

    private fun create(context: Context, key: MasterKey) = EncryptedSharedPreferences.create(
        context, FILE, key,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun load(key: String): String? = prefs.getString(key, null)
    fun save(value: String, key: String) = prefs.edit().putString(key, value).apply()
    fun delete(key: String) = prefs.edit().remove(key).apply()

    private const val FILE = "college.secure"
}

/** iOS の UserDefaults に相当する、暗号化しない小さな設定値の置き場 */
object Defaults {
    lateinit var prefs: SharedPreferences
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("college.defaults", Context.MODE_PRIVATE)
    }
}
