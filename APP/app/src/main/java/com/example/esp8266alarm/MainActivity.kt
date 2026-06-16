package com.example.esp8266alarm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.converter.scalars.ScalarsConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

data class AlarmStatus(
    val temperature: Float,
    @SerializedName("alarm_enabled") val alarmEnabled: Boolean,
    @SerializedName("alarm_hour") val alarmHour: Int,
    @SerializedName("alarm_minute") val alarmMinute: Int,
    @SerializedName("alarm_track") val alarmTrack: Int,
    val volume: Int,
    @SerializedName("is_ringing") val isRinging: Boolean
)

data class ControlRequest(
    val action: String,
    val hour: Int? = null,
    val minute: Int? = null,
    val track: Int? = null,
    val volume: Int? = null,
    val enabled: Boolean? = null
)

interface AlarmApi {
    @GET("/status")
    suspend fun getStatus(): Response<AlarmStatus>

    @POST("/control")
    suspend fun sendControl(@Body request: ControlRequest): Response<String>
}

object AlarmNetwork {
    private const val BASE_URL = "http://192.168.4.1/"

    val api: AlarmApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(ScalarsConverterFactory.create())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AlarmApi::class.java)
    }
}

class AlarmViewModel : ViewModel() {
    private val _status = MutableStateFlow<AlarmStatus?>(null)
    val status: StateFlow<AlarmStatus?> = _status

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init { startPolling() }

    private fun startPolling() {
        viewModelScope.launch {
            while (true) {
                try {
                    val response = AlarmNetwork.api.getStatus()
                    if (response.isSuccessful) {
                        _status.value = response.body()
                        _error.value = null
                    } else {
                        _error.value = "Ошибка сервера: ${response.code()}"
                    }
                } catch (_: Exception) {
                    _error.value = "Нет связи с будильником. Подключитесь к Wi-Fi AlarmClock_ESP"
                }
                delay(2000)
            }
        }
    }

    fun saveAlarmSettings(hour: Int, minute: Int, track: Int, volume: Int) {
        viewModelScope.launch {
            try {
                AlarmNetwork.api.sendControl(
                    ControlRequest("set_alarm", hour, minute, track, volume, true)
                )
            } catch (_: Exception) { _error.value = "Не удалось сохранить" }
        }
    }

    fun disableAlarm() {
        viewModelScope.launch {
            try { AlarmNetwork.api.sendControl(ControlRequest("set_alarm", enabled = false)) }
            catch (_: Exception) { _error.value = "Не удалось выключить" }
        }
    }

    fun playTrack(trackId: Int) {
        viewModelScope.launch {
            try { AlarmNetwork.api.sendControl(ControlRequest("play_track", track = trackId)) }
            catch (_: Exception) { _error.value = "Ошибка плеера" }
        }
    }

    fun stopMusic() {
        viewModelScope.launch {
            try { AlarmNetwork.api.sendControl(ControlRequest("stop")) }
            catch (_: Exception) { _error.value = "Не удалось остановить" }
        }
    }
}

@Composable
fun AlarmClockScreen(viewModel: AlarmViewModel) {
    val status by viewModel.status.collectAsState()
    val error by viewModel.error.collectAsState()

    var hourInput by remember { mutableStateOf(0) }
    var minuteInput by remember { mutableStateOf(0) }
    var selectedTrack by remember { mutableStateOf(1) }
    var volumeInput by remember { mutableStateOf(20f) }

    LaunchedEffect(status) {
        status?.let {
            hourInput = it.alarmHour
            minuteInput = it.alarmMinute
            selectedTrack = it.alarmTrack
            volumeInput = it.volume.toFloat()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            error?.let {
                Text(text = it, color = Color.Red, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Температура:", fontSize = 18.sp)
                        Text("${status?.temperature ?: "--"} °C", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Статус:", fontSize = 18.sp)
                        val (text, color) = when {
                            status?.isRinging == true -> "ЗВОНИТ!" to Color(0xFFE6A23C)
                            status?.alarmEnabled == true -> "ВКЛ" to Color(0xFF67C23A)
                            else -> "ВЫКЛ" to Color(0xFFF56C6C)
                        }
                        Text(
                            text = text, color = Color.White,
                            modifier = Modifier
                                .background(color, shape = MaterialTheme.shapes.small)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                    Text("Установка времени:", fontWeight = FontWeight.Medium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(80.dp)
                        ) {
                            Text(text = "Часы", fontSize = 12.sp, color = Color.Gray)
                            IconButton(
                                onClick = { hourInput = if (hourInput >= 23) 0 else hourInput + 1 },
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
                            ) {
                                Text("▲", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Text(
                                text = hourInput.toString().padStart(2, '0'),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            IconButton(
                                onClick = { hourInput = if (hourInput <= 0) 23 else hourInput - 1 },
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
                            ) {
                                Text("▼", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }

                        Text(
                            text = ":",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, bottom = 24.dp)
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(80.dp)
                        ) {
                            Text(text = "Минуты", fontSize = 12.sp, color = Color.Gray)
                            IconButton(
                                onClick = { minuteInput = if (minuteInput >= 59) 0 else minuteInput + 1 },
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
                            ) {
                                Text("▲", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Text(
                                text = minuteInput.toString().padStart(2, '0'),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            IconButton(
                                onClick = { minuteInput = if (minuteInput <= 0) 59 else minuteInput - 1 },
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
                            ) {
                                Text("▼", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }

                    Text("Выбор трека:")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf(1, 2, 3).forEach { trackId ->
                            FilterChip(
                                selected = selectedTrack == trackId,
                                onClick = { selectedTrack = trackId },
                                label = { Text("Трек $trackId") }
                            )
                        }
                    }

                    Text("Громкость: ${volumeInput.toInt()}")
                    Slider(value = volumeInput, onValueChange = { volumeInput = it }, valueRange = 0f..30f)

                    Button(
                        onClick = { viewModel.saveAlarmSettings(hourInput, minuteInput, selectedTrack, volumeInput.toInt()) },
                        modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF67C23A))
                    ) { Text("Сохранить и Включить", color = Color.White) }

                    Button(
                        onClick = { viewModel.disableAlarm() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF56C6C))
                    ) {
                        Text("Выключить будильник", color = Color.White)
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Тест музыки", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.playTrack(selectedTrack) }, modifier = Modifier.weight(1f)) { Text("Играть") }
                        Button(onClick = { viewModel.stopMusic() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)) { Text("Стоп") }
                    }
                }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val alarmViewModel = AlarmViewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AlarmClockScreen(viewModel = alarmViewModel)
            }
        }
    }
}