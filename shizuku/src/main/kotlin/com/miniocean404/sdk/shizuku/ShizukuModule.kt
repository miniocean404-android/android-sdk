package com.miniocean404.sdk.shizuku

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Shizuku 命令数据源绑定。
 */
@Module
@InstallIn(SingletonComponent::class)
public abstract class ShizukuModule {
    @Binds
    @Singleton
    public abstract fun bindCommandSource(source: ShizukuShellCommandSource): ShizukuCommandSource
}
