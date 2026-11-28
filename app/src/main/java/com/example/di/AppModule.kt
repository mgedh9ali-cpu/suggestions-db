package com.example.di

import android.content.Context
import com.example.ai.AiAutomationRepository
import com.example.ai.AudioRecorderHelper
import com.example.ai.PcmAudioPlayer
import com.example.automation.BatteryHealthMonitor
import com.example.automation.OemCompatibilityManager
import com.example.automation.StateSnapshotManager
import com.example.data.apps.InstalledAppsProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationRuleDao
import com.example.data.local.ExecutionLogDao
import com.example.data.local.NotificationRuleDao
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository
import com.example.data.repository.NotificationRuleRepository
import com.example.domain.usecase.ComputeAnalyticsUseCase
import com.example.domain.usecase.PanicModeUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getInstance(context)
    }

    @Provides
    fun provideAutomationRuleDao(db: AppDatabase): AutomationRuleDao = db.automationRuleDao()

    @Provides
    fun provideExecutionLogDao(db: AppDatabase): ExecutionLogDao = db.executionLogDao()

    @Provides
    fun provideNotificationRuleDao(db: AppDatabase): NotificationRuleDao = db.notificationRuleDao()

    @Provides
    @Singleton
    fun provideAutomationRuleRepository(dao: AutomationRuleDao): AutomationRuleRepository {
        return AutomationRuleRepository(dao)
    }

    @Provides
    @Singleton
    fun provideExecutionLogRepository(dao: ExecutionLogDao): ExecutionLogRepository {
        return ExecutionLogRepository(dao)
    }

    @Provides
    @Singleton
    fun provideNotificationRuleRepository(dao: NotificationRuleDao): NotificationRuleRepository {
        return NotificationRuleRepository(dao)
    }

    @Provides
    @Singleton
    fun provideUserPreferencesRepository(@ApplicationContext context: Context): UserPreferencesRepository {
        return UserPreferencesRepository(context)
    }

    @Provides
    @Singleton
    fun provideInstalledAppsProvider(@ApplicationContext context: Context): InstalledAppsProvider {
        return InstalledAppsProvider(context)
    }

    @Provides
    @Singleton
    fun provideOemCompatibilityManager(@ApplicationContext context: Context): OemCompatibilityManager {
        return OemCompatibilityManager(context)
    }

    @Provides
    @Singleton
    fun provideBatteryHealthMonitor(
        @ApplicationContext context: Context,
        oemCompatibilityManager: OemCompatibilityManager
    ): BatteryHealthMonitor {
        return BatteryHealthMonitor(context, oemCompatibilityManager)
    }

    @Provides
    @Singleton
    fun provideStateSnapshotManager(
        @ApplicationContext context: Context,
        executionLogRepository: ExecutionLogRepository
    ): StateSnapshotManager {
        return StateSnapshotManager(context, executionLogRepository)
    }

    @Provides
    @Singleton
    fun provideAiAutomationRepository(): AiAutomationRepository = AiAutomationRepository()

    @Provides
    fun provideAudioRecorderHelper(): AudioRecorderHelper = AudioRecorderHelper()

    @Provides
    fun providePcmAudioPlayer(): PcmAudioPlayer = PcmAudioPlayer()

    @Provides
    @Singleton
    fun provideComputeAnalyticsUseCase(): ComputeAnalyticsUseCase = ComputeAnalyticsUseCase()

    @Provides
    @Singleton
    fun providePanicModeUseCase(
        @ApplicationContext context: Context,
        ruleRepository: AutomationRuleRepository,
        logRepository: ExecutionLogRepository,
        preferencesRepository: UserPreferencesRepository
    ): PanicModeUseCase {
        return PanicModeUseCase(
            context = context,
            ruleRepository = ruleRepository,
            logRepository = logRepository,
            preferencesRepository = preferencesRepository
        )
    }
}
