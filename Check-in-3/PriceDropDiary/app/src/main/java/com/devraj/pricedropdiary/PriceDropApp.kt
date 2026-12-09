package com.devraj.pricedropdiary

import android.app.Application
import android.content.Context
import com.devraj.pricedropdiary.data.PriceDropDatabase
import com.devraj.pricedropdiary.data.PriceDropRepository
import com.devraj.pricedropdiary.notify.BuyNotifier

/** Manual dependency injection: one database, one repository, one notifier for the whole app. */
class AppContainer(context: Context) {
    val database: PriceDropDatabase by lazy { PriceDropDatabase.build(context) }
    val repository: PriceDropRepository by lazy { PriceDropRepository(database) }
    val notifier: BuyNotifier by lazy { BuyNotifier(context).also { it.ensureChannel() } }
}

class PriceDropApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
