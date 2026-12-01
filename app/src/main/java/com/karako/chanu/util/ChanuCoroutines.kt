package com.karako.chanu.util

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Callable
import java.util.concurrent.Executor
import java.util.function.Consumer
import java.util.function.Function

/**
 * Entry point for background work.
 *
 * Every asynchronous path in Chanu goes through here so the app has one place
 * that decides which dispatcher runs a task and how long its scope lives. The
 * Java call sites stay readable:
 *
 *     ChanuCoroutines.background(this, () -> { ...disk... });
 *     ChanuCoroutines.backgroundThenMain(this, () -> { ...disk... }, () -> { ...ui... });
 *
 * Passing a [LifecycleOwner] cancels pending work when the owner is destroyed.
 * Omitting it uses the process-wide scope, which is right for widgets,
 * services and the application object.
 */
object ChanuCoroutines {

    private const val TAG = "ChanuCoroutines"

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Uncaught coroutine failure", throwable)
    }

    /** Process-wide scope for work that is not tied to a screen. */
    private val applicationScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    private val ownerScopes =
        Collections.synchronizedMap(WeakHashMap<LifecycleOwner, CoroutineScope>())

    @JvmStatic
    val io: CoroutineDispatcher
        get() = Dispatchers.IO

    @JvmStatic
    val default: CoroutineDispatcher
        get() = Dispatchers.Default

    @JvmStatic
    val main: CoroutineDispatcher
        get() = Dispatchers.Main.immediate

    /**
     * Returns the lifecycle-bound scope of [owner], creating it on first use.
     * Repeated calls reuse the scope; destroying the owner cancels it.
     */
    @JvmStatic
    fun scope(owner: LifecycleOwner): CoroutineScope = synchronized(ownerScopes) {
        ownerScopes[owner]?.let { return it }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
        ownerScopes[owner] = scope
        owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                scope.cancel()
                synchronized(ownerScopes) { ownerScopes.remove(owner) }
            }
        })
        scope
    }

    // ---------------------------------------------------------------------
    // Java-friendly Runnable entry points
    // ---------------------------------------------------------------------

    /** Runs blocking disk or network work on [Dispatchers.IO]. */
    @JvmStatic
    fun background(work: Runnable): Job = applicationScope.launch(Dispatchers.IO) { work.run() }

    /** Runs blocking disk or network work on [Dispatchers.IO], cancelled with [owner]. */
    @JvmStatic
    fun background(owner: LifecycleOwner, work: Runnable): Job =
        scope(owner).launch(Dispatchers.IO) { work.run() }

    /** Runs CPU-heavy work on [Dispatchers.Default]. */
    @JvmStatic
    fun compute(work: Runnable): Job = applicationScope.launch(Dispatchers.Default) { work.run() }

    /** Runs CPU-heavy work on [Dispatchers.Default], cancelled with [owner]. */
    @JvmStatic
    fun compute(owner: LifecycleOwner, work: Runnable): Job =
        scope(owner).launch(Dispatchers.Default) { work.run() }

    /** Posts [work] to the main thread. */
    @JvmStatic
    fun mainThread(work: Runnable): Job =
        applicationScope.launch(Dispatchers.Main.immediate) { work.run() }

    /** Posts [work] to the main thread, cancelled with [owner]. */
    @JvmStatic
    fun mainThread(owner: LifecycleOwner, work: Runnable): Job =
        scope(owner).launch(Dispatchers.Main.immediate) { work.run() }

    /**
     * Runs [work] on [Dispatchers.IO], then [done] on the main thread. If the
     * owner is destroyed while [work] runs, [done] never executes.
     */
    @JvmStatic
    fun backgroundThenMain(work: Runnable, done: Runnable): Job =
        applicationScope.launch(Dispatchers.IO) {
            work.run()
            withContext(Dispatchers.Main.immediate) { done.run() }
        }

    /** Lifecycle-bound variant of [backgroundThenMain]. */
    @JvmStatic
    fun backgroundThenMain(owner: LifecycleOwner, work: Runnable, done: Runnable): Job =
        scope(owner).launch(Dispatchers.IO) {
            work.run()
            withContext(Dispatchers.Main.immediate) { done.run() }
        }

    /** Runs [work] on [Dispatchers.Default], then [done] on the main thread. */
    @JvmStatic
    fun computeThenMain(work: Runnable, done: Runnable): Job =
        applicationScope.launch(Dispatchers.Default) {
            work.run()
            withContext(Dispatchers.Main.immediate) { done.run() }
        }

    /** Lifecycle-bound variant of [computeThenMain]. */
    @JvmStatic
    fun computeThenMain(owner: LifecycleOwner, work: Runnable, done: Runnable): Job =
        scope(owner).launch(Dispatchers.Default) {
            work.run()
            withContext(Dispatchers.Main.immediate) { done.run() }
        }

    /**
     * Runs [work] off the main thread and delivers its result to [done] on the
     * main thread. This is the replacement for the old `AsyncTask` subclasses.
     * Cancelling the returned [Job] prevents [done] from running.
     */
    @JvmStatic
    fun <T> call(work: Callable<T>, done: Consumer<T>): Job =
        call(null, work, done)

    /** Lifecycle-bound variant of [call]; the work stops with [owner]. */
    @JvmStatic
    fun <T> call(owner: LifecycleOwner?, work: Callable<T>, done: Consumer<T>): Job {
        val target = if (owner == null) applicationScope else scope(owner)
        return target.launch(Dispatchers.IO) {
            val result = work.call()
            withContext(Dispatchers.Main.immediate) { done.accept(result) }
        }
    }

    /** Replaces `Handler.postDelayed` for one-shot main-thread work. */
    @JvmStatic
    fun delayMain(delayMillis: Long, work: Runnable): Job =
        applicationScope.launch(Dispatchers.Main.immediate) {
            delay(delayMillis)
            work.run()
        }

    /** Lifecycle-bound variant of [delayMain]. */
    @JvmStatic
    fun delayMain(owner: LifecycleOwner, delayMillis: Long, work: Runnable): Job =
        scope(owner).launch(Dispatchers.Main.immediate) {
            delay(delayMillis)
            work.run()
        }

    /** Replaces `Handler.postDelayed` timers that only sleep off the main thread. */
    @JvmStatic
    fun delayBackground(delayMillis: Long, work: Runnable): Job =
        applicationScope.launch(Dispatchers.IO) {
            delay(delayMillis)
            work.run()
        }

    /** Lifecycle-bound variant of [delayBackground]. */
    @JvmStatic
    fun delayBackground(owner: LifecycleOwner, delayMillis: Long, work: Runnable): Job =
        scope(owner).launch(Dispatchers.IO) {
            delay(delayMillis)
            work.run()
        }

    /** Cancels a job returned by this object; safe to call with null. */
    @JvmStatic
    fun cancel(job: Job?) {
        job?.cancel()
    }

    /**
     * Exposes [Dispatchers.IO] as an [Executor] for third-party APIs that
     * require one, such as Cronet. Work still runs on the coroutine IO pool
     * instead of a separately created thread.
     */
    @JvmStatic
    fun ioExecutor(): Executor = Dispatchers.IO.asExecutor()

    /**
     * Runs [worker] for every item in [items] concurrently on [Dispatchers.IO]
     * and returns the results in the original order.
     *
     * This blocks the calling thread until every task finishes, so it is meant
     * for call sites that already run on a background thread and need a
     * structured replacement for a temporary `ExecutorService`.
     */
    @JvmStatic
    fun <T, R> parallelMap(items: List<T>, worker: Function<T, R>): List<R> = runBlocking {
        coroutineScope {
            items.map { item -> async(Dispatchers.IO) { worker.apply(item) } }.awaitAll()
        }
    }
}
