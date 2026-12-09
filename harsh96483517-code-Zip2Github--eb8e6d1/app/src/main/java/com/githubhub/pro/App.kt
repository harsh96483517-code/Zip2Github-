package com.githubhub.pro

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.githubhub.pro.core.TokenStore
import com.githubhub.pro.data.BuildService
import com.githubhub.pro.data.GitHubRepo
import com.githubhub.pro.data.local.HubDb

class App : Application() {
    lateinit var tokens: TokenStore
    lateinit var repo: GitHubRepo
    lateinit var db: HubDb
    lateinit var build: BuildService
    override fun onCreate() {
        super.onCreate()
        tokens = TokenStore(this); repo = GitHubRepo(this, tokens); db = HubDb.create(this)
        build = BuildService(repo, db.dao())
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("builds", "Build status", NotificationManager.IMPORTANCE_DEFAULT))
    }
}
