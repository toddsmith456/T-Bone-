package social.tbone.translation

import android.os.Build
import androidx.annotation.RequiresApi

/** Kept in a separate class so API 26/27 never verifies translate-kit classes. */
@RequiresApi(Build.VERSION_CODES.P)
internal fun createNativeEngine(): TranslationNativeEngine = TranslateKitEngineApi28()
