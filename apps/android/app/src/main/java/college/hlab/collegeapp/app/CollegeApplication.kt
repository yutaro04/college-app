package college.hlab.collegeapp.app

import android.app.Application
import college.hlab.collegeapp.infrastructure.auth.GoogleAuth
import college.hlab.collegeapp.infrastructure.notifications.LocalNotifier
import college.hlab.collegeapp.infrastructure.persistence.Defaults
import college.hlab.collegeapp.infrastructure.persistence.SecureStore

class CollegeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
        SecureStore.init(this)
        Defaults.init(this)
        GoogleAuth.init(this)
        LocalNotifier.createChannels(this)
    }
}
