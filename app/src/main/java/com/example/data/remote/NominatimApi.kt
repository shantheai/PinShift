package com.example.data.remote

import com.example.data.model.SearchResult
import com.example.util.GeoMath
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class NominatimPlaceDto(
    @param:Json(name = "display_name") val displayName: String? = null,
    @param:Json(name = "name") val name: String? = null,
    @param:Json(name = "lat") val lat: String? = null,
    @param:Json(name = "lon") val lon: String? = null,
    @param:Json(name = "address") val address: NominatimAddressDto? = null
)

@JsonClass(generateAdapter = true)
data class NominatimAddressDto(
    @param:Json(name = "road") val road: String? = null,
    @param:Json(name = "neighbourhood") val neighbourhood: String? = null,
    @param:Json(name = "suburb") val suburb: String? = null,
    @param:Json(name = "city") val city: String? = null,
    @param:Json(name = "town") val town: String? = null,
    @param:Json(name = "village") val village: String? = null,
    @param:Json(name = "state") val state: String? = null,
    @param:Json(name = "country") val country: String? = null
)

interface NominatimApi {
    @GET("search")
    suspend fun searchPlaces(
        @Query("q") query: String,
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("limit") limit: Int = 6
    ): List<NominatimPlaceDto>

    @GET("reverse")
    suspend fun reverseGeocode(
        @Query("lat") latitude: Double,
        @Query("lon") longitude: Double,
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1
    ): NominatimPlaceDto
}

class GeocodingRepository {
    private val api: NominatimApi by lazy {
        val userAgentInterceptor = Interceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "PinShiftAndroid/1.0 (https://pinshift.app)")
                .header("Accept", "application/json")
                .build()
            chain.proceed(request)
        }

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        Retrofit.Builder()
            .baseUrl("https://nominatim.openstreetmap.org/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NominatimApi::class.java)
    }

    suspend fun search(query: String): Result<List<SearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        // Support direct lat,lng entry without network call
        GeoMath.parseCoordinates(trimmed)?.let { point ->
            return@withContext Result.success(
                listOf(
                    SearchResult(
                        displayName = GeoMath.formatCoord(point.latitude, point.longitude, 5),
                        shortTitle = "Direct Coordinates",
                        subtitle = GeoMath.formatCoord(point.latitude, point.longitude, 5),
                        latitude = point.latitude,
                        longitude = point.longitude
                    )
                )
            )
        }

        runCatching {
            api.searchPlaces(trimmed).mapNotNull { dto ->
                val lat = dto.lat?.toDoubleOrNull() ?: return@mapNotNull null
                val lon = dto.lon?.toDoubleOrNull() ?: return@mapNotNull null
                val display = dto.displayName ?: return@mapNotNull null
                val parts = display.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val title = dto.name?.takeIf { it.isNotBlank() } ?: parts.firstOrNull() ?: display
                val subtitle = parts.drop(1).take(3).joinToString(", ")
                    .ifBlank { GeoMath.formatCoord(lat, lon, 4) }
                SearchResult(
                    displayName = display,
                    shortTitle = title,
                    subtitle = subtitle,
                    latitude = lat,
                    longitude = lon
                )
            }
        }
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dto = api.reverseGeocode(lat, lng)
            val addr = dto.address
            val primary = dto.name?.takeIf { it.isNotBlank() }
                ?: addr?.road?.takeIf { it.isNotBlank() }
                ?: addr?.neighbourhood?.takeIf { it.isNotBlank() }
                ?: addr?.suburb?.takeIf { it.isNotBlank() }
            val locality = addr?.city ?: addr?.town ?: addr?.village ?: addr?.state
            val country = addr?.country

            listOfNotNull(primary, locality, if (primary == null) country else null)
                .distinct()
                .joinToString(", ")
                .ifBlank {
                    dto.displayName
                        ?.split(",")
                        ?.take(2)
                        ?.joinToString(",")
                        ?.trim()
                }
        }.getOrNull()
    }
}
