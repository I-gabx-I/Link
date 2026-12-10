package com.example.link

import android.app.Application
import com.example.link.data.AuthRepository
import com.example.link.data.ConnectionStore
import com.example.link.data.DocumentsStore
import com.example.link.data.GuardianRepository
import com.example.link.data.PhoneContactsReader
import com.example.link.device.DeviceActions
import com.example.link.device.ReturnShortcut

class GuardianApplication : Application() {
    lateinit var connectionStore: ConnectionStore
        private set
    lateinit var repository: GuardianRepository
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var documentsStore: DocumentsStore
        private set
    lateinit var deviceActions: DeviceActions
        private set
    lateinit var returnShortcut: ReturnShortcut
        private set
    lateinit var phoneContactsReader: PhoneContactsReader
        private set

    override fun onCreate() {
        super.onCreate()
        connectionStore = ConnectionStore(this)
        authRepository = AuthRepository(this)
        repository = GuardianRepository(connectionStore, authRepository)
        documentsStore = DocumentsStore(this)
        returnShortcut = ReturnShortcut(this)
        deviceActions = DeviceActions(this, documentsStore, repository, returnShortcut)
        phoneContactsReader = PhoneContactsReader(this)
    }
}
