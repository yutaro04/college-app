package college.hlab.collegeapp.app

import android.content.Context

/** アプリ全体の Context（ファイルの置き場所・通知などに使う）。`CollegeApplication` が起動時に入れる */
object AppContext {
    lateinit var context: Context
        private set

    fun init(context: Context) {
        this.context = context.applicationContext
    }
}
