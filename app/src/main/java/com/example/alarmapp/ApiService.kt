package com.example.alarmapp

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

data class AuthRequest(val nickname: String, val pin: String)
data class UserResponse(val id: String, val nickname: String, val pin: String)

interface ApiService {
    @POST("/api/users/register")
    suspend fun register(@Body user: UserResponse): Response<Void>

    @POST("/api/users/login")
    suspend fun login(@Body request: AuthRequest): Response<UserResponse>

    @POST("/api/sync/{userId}/richmemos")
    suspend fun syncRichMemos(@Path("userId") userId: String, @Body memos: List<com.example.alarmapp.RichMemo>): Response<Void>

    @GET("/api/sync/{userId}/richmemos")
    suspend fun getRichMemos(@Path("userId") userId: String): Response<List<com.example.alarmapp.RichMemo>>

    @retrofit2.http.DELETE("/api/sync/{userId}/richmemos/{id}")
    suspend fun deleteRichMemo(@Path("userId") userId: String, @Path("id") id: String): Response<Void>

    @POST("/api/sync/{userId}/memos")
    suspend fun syncMemos(@Path("userId") userId: String, @Body memos: List<LocationMemo>): Response<Void>

    @GET("/api/sync/{userId}/memos")
    suspend fun getMemos(@Path("userId") userId: String): Response<List<LocationMemo>>

    @POST("/api/sync/{userId}/steps")
    suspend fun syncSteps(@Path("userId") userId: String, @Body steps: List<StepData>): Response<Void>

    @GET("/api/sync/{userId}/steps")
    suspend fun getSteps(@Path("userId") userId: String): Response<List<StepData>>

    @POST("/api/sync/{userId}/alarms")
    suspend fun syncAlarms(@Path("userId") userId: String, @Body alarms: List<com.example.alarmapp.AlarmItem>): Response<Void>

    @GET("/api/sync/{userId}/alarms")
    suspend fun getAlarms(@Path("userId") userId: String): Response<List<com.example.alarmapp.AlarmItem>>

    @POST("/api/sync/{userId}/medications")
    suspend fun syncMedications(@Path("userId") userId: String, @Body data: Map<String, @JvmSuppressWildcards Any>): Response<Void>

    @GET("/api/sync/{userId}/medications")
    suspend fun getMedications(@Path("userId") userId: String): Response<Map<String, @JvmSuppressWildcards Any>>

    @POST("/api/sync/{userId}/hospitals")
    suspend fun syncHospitals(@Path("userId") userId: String, @Body visits: List<HospitalVisit>): Response<Void>

    @GET("/api/sync/{userId}/hospitals")
    suspend fun getHospitals(@Path("userId") userId: String): Response<List<HospitalVisit>>

    @retrofit2.http.Multipart
    @POST("/api/images/upload")
    suspend fun uploadImage(
        @retrofit2.http.Part file: okhttp3.MultipartBody.Part,
        @retrofit2.http.Part("filename") filename: okhttp3.RequestBody
    ): Response<Void>

    @GET("/api/images/{filename}")
    @retrofit2.http.Streaming
    suspend fun downloadImage(@Path("filename") filename: String): Response<okhttp3.ResponseBody>
}

object ApiClient {
    // 10.0.2.2 is the special alias for your host loopback interface (127.0.0.1 on your development machine) in Android Emulator.
    // If testing on a real device on the same WiFi, you need to put the PC's actual IP address here (e.g. 192.168.0.x).
    // The user's PC is running PostgreSQL, so they will likely run the Spring Boot server there too.
    var BASE_URL = "http://116.123.208.138:8099/"

    val instance: ApiService by lazy {
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
