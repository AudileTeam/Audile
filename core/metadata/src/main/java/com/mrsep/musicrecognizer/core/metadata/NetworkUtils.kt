package com.mrsep.musicrecognizer.core.metadata

import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkError
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.IOException

internal suspend inline fun <reified T> HttpClient.getJson(
    url: String,
    block: HttpRequestBuilder.() -> Unit,
): NetworkResult<T> {
    val response = try {
        get(url, block)
    } catch (e: IOException) {
        return NetworkError.BadConnection(e.message)
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        return NetworkError.UnhandledError(message = e.message.orEmpty(), cause = e)
    }
    if (!response.status.isSuccess()) {
        return NetworkError.HttpError(
            code = response.status.value,
            message = response.status.description,
        )
    }
    return try {
        NetworkResult.Success(response.body())
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        NetworkError.UnhandledError(message = e.message.orEmpty(), cause = e)
    }
}

internal inline fun <T, R> NetworkResult<T>.map(transform: (T) -> R): NetworkResult<R> {
    return when (this) {
        is NetworkResult.Success -> NetworkResult.Success(transform(data))
        is NetworkError -> this
    }
}