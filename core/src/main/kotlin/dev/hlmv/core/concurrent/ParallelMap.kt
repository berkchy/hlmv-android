package dev.hlmv.core.concurrent

import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/**
 * Cihazın mantıksal çekirdek sayısı kadar iş parçacığıyla [items] üzerinde
 * [transform] fonksiyonunu paralel çalıştırır ve sonuçları giriş sırasıyla
 * döndürür. Sıra korunduğu için çağıran taraf çıktıyı sıralı tüketebilir.
 *
 * İş parçaları bağımsız (ortak değiştirilebilir durum paylaşmayan) işler için
 * güvenlidir. Görevde oluşan hata, orijinal istisna olarak yeniden fırlatılır.
 */
internal fun <T, R> parallelMapInOrder(items: List<T>, transform: (T) -> R): List<R> {
    if (items.size <= 1) return items.map(transform)
    val threads = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    if (threads <= 1) return items.map(transform)
    val pool = Executors.newFixedThreadPool(minOf(items.size, threads))
    try {
        val futures = items.map { item -> pool.submit(Callable { transform(item) }) }
        return futures.map { future ->
            try {
                future.get()
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        }
    } finally {
        pool.shutdown()
    }
}
