package social.tbone.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.meadowmark.theme.MeadowmarkThemeState
import javax.inject.Singleton

/** Provides the Meadowmark engine's own persisted state (separate from every other engine). */
@Module
@InstallIn(SingletonComponent::class)
object MeadowmarkModule {
    @Provides
    @Singleton
    fun provideMeadowmarkThemeState(
        @ApplicationContext context: Context,
    ): MeadowmarkThemeState = MeadowmarkThemeState(context)
}
