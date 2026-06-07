#include <Wire.h>
#include <LiquidCrystal_I2C.h>
#include <RTClib.h>
#include <DHT.h>
#include "DFRobotDFPlayerMini.h"  
#include <ESP8266WiFi.h>
#include <ESP8266WebServer.h>
#include <SoftwareSerial.h>
#include <ArduinoJson.h>


#define dht_pin 13       
#define button_pin 16    
#define MP3_RX 14        
#define MP3_TX 12       

float temperatura = 0;
unsigned long lastread = 0;

int ALARM_HOUR = 23;
int ALARM_MIN  = 19;
int alarmTrack = 1;
int volumeLevel = 20;

bool alarmEnabled = true;
bool alarmRinging = false;

LiquidCrystal_I2C lcd(0x27,16,2);
RTC_DS3231 rtc;
DHT dht(dht_pin,DHT22);
SoftwareSerial mp3Serial(MP3_RX, MP3_TX);
DFRobotDFPlayerMini mp3;
ESP8266WebServer server(80);


const char INDEX_HTML[] PROGMEM = R"rawliteral(
<!DOCTYPE html>
<html lang="ru">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Будильник</title>
    <style>
        body { font-family: Arial, sans-serif; max-width: 400px; margin: 20px auto; padding: 20px; background: #ffffff; }
        h1 { text-align: center; color: #333; }
        .section { background: white; padding: 15px; margin-bottom: 15px; border-radius: 8px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); }
        .row { display: flex; justify-content: space-between; margin: 10px 0; align-items: center; }
        input[type="number"], select { width: 100%; padding: 8px; font-size: 16px; text-align: center; margin-top: 5px; }
        button { width: 100%; padding: 12px; margin: 5px 0; font-size: 16px; cursor: pointer; border: none; border-radius: 5px; }
        .btn-blue { background: #28a745; color: white; }
        .btn-red { background: #dc3545; color: white; }
        .status { padding: 5px 10px; border-radius: 4px; font-weight: bold; }
        .on { background: #d4edda; color: #155724; }
        .off { background: #f8d7da; color: #721c24; }
        .ringing { background: #fff3cd; color: #856404; }
    </style>
</head>
<body>
    <h1>  Будильник</h1>
    
    <div class="section">
        <div class="row"><span> Температура:</span><b><span id="temp">--</span> °C</b></div>
        <div class="row"><span> Будильник:</span><span id="status" class="status off">Загрузка...</span></div>
    </div>

    <div class="section">
        <h3> Настройки</h3>
        <div class="row">
            <div style="width:45%">
                <label>Часы</label>
                <input type="number" id="hour" min="0" max="23">
            </div>
            <div style="width:45%">
                <label>Минуты</label>
                <input type="number" id="minute" min="0" max="59">
            </div>
        </div>
        <div style="margin-top:10px">
            <label>Трек будильника</label>
            <select id="trackSelect">
                <option value="1">Трек 1 (0001.mp3)</option>
                <option value="2">Трек 2 (0002.mp3)</option>
                <option value="3">Трек 3 (0003.mp3)</option>
            </select>
        </div>
        <div style="margin-top:10px">
            <label>Громкость</label>
            <input type="number" id="volume" min="0" max="30" value="20">
        </div>
        <button class="btn-blue" onclick="saveSettings()"> Сохранить и Включить</button>
        <button class="btn-red" onclick="disableAlarm()"> Выключить</button>
    </div>

    <div class="section">
        <h3>Тест музыки</h3>
        <button class="btn-blue" onclick="playNow()"> Играть выбранный трек</button>
        <button class="btn-red" onclick="stopMusic()"> Стоп</button>
    </div>

    <button class="btn-red" onclick="stopAlarm()" style="font-size: 18px; padding: 15px;">
         Выключить будильник
    </button>

    <script>
        async function load() {
            try {
                const r = await fetch('/status');
                const d = await r.json();
                
                document.getElementById('temp').textContent = d.temperature.toFixed(1);
                
                const activeEl = document.activeElement;
                if (activeEl !== document.getElementById('hour')) 
                    document.getElementById('hour').value = d.alarm_hour;
                if (activeEl !== document.getElementById('minute')) 
                    document.getElementById('minute').value = d.alarm_minute;
                if (activeEl !== document.getElementById('trackSelect')) 
                    document.getElementById('trackSelect').value = d.alarm_track;
                if (activeEl !== document.getElementById('volume')) 
                    document.getElementById('volume').value = d.volume;
                
                const s = document.getElementById('status');
                if (d.is_ringing) {
                    s.textContent = ' ЗВОНИТ!';
                    s.className = 'status ringing';
                } else if (d.alarm_enabled) {
                    s.textContent = ' ВКЛ';
                    s.className = 'status on';
                } else {
                    s.textContent = ' ВЫКЛ';
                    s.className = 'status off';
                }
            } catch(e) { console.error(e); }
        }

        async function cmd(action, params = {}) {
            try {
                await fetch('/control', { 
                    method: 'POST', 
                    headers: {'Content-Type': 'application/json'}, 
                    body: JSON.stringify({action, ...params}) 
                });
                load();
            } catch(e) { alert('Ошибка соединения'); }
        }

        function saveSettings() {
            cmd('set_alarm', {
                hour: parseInt(document.getElementById('hour').value),
                minute: parseInt(document.getElementById('minute').value),
                track: parseInt(document.getElementById('trackSelect').value),
                volume: parseInt(document.getElementById('volume').value),
                enabled: true
            });
        }

        function disableAlarm() { cmd('set_alarm', {enabled: false}); }
        function playNow() { cmd('play_track', {track: parseInt(document.getElementById('trackSelect').value)}); }
        function stopMusic() { cmd('stop'); }
        function stopAlarm() { cmd('stop'); }

        setInterval(load, 2000);
        load();
    </script>
</body>
</html>
)rawliteral";


void setup() {
  Serial.begin(115200);
  delay(500); yield();
  
  Wire.begin(D2, D1);
  lcd.init(); lcd.backlight(); lcd.clear();
  lcd.print("Starting...");
  delay(300); yield();

  if (!rtc.begin()) { lcd.print("RTC ERR"); while(1) yield(); }
  delay(200); yield();

  dht.begin();
  pinMode(button_pin, INPUT_PULLUP);
  delay(200); yield();

  mp3Serial.begin(9600);
  delay(500); yield();
  if (!mp3.begin(mp3Serial)) { lcd.print("MP3 ERR"); while(1) yield(); }
  mp3.volume(volumeLevel);
  delay(200); yield();

  lcd.clear(); lcd.print("WiFi AP...");
  WiFi.mode(WIFI_AP);
  WiFi.softAP("AlarmClock_ESP", "12345678");
  delay(1000); yield();

  lcd.init(); lcd.backlight(); lcd.clear();
  lcd.print("IP: "); lcd.print(WiFi.softAPIP());
  delay(1500); yield();

  server.on("/", HTTP_GET, [](){ server.send_P(200, "text/html", INDEX_HTML); });
  server.on("/status", HTTP_GET, handleStatus);
  server.on("/control", HTTP_POST, handleControl);
  server.begin();
  
  lcd.clear();
}


void loop() {
  server.handleClient();
  yield();

  DateTime now = rtc.now();
  
  lcd.setCursor(0, 0); lcd.print("                ");
  lcd.setCursor(0, 0);
  lcd.print(now.hour()); lcd.print(":");
  if(now.minute()<10) lcd.print("0"); lcd.print(now.minute()); lcd.print(":");
  if(now.second()<10) lcd.print("0"); lcd.print(now.second());
  lcd.setCursor(9, 0); lcd.print(now.day()); lcd.print("."); lcd.print(now.month());

  if (millis() - lastread >= 2000) {
    float t = dht.readTemperature();
    if (!isnan(t)) {
      temperatura = t;
      lastread = millis();
      lcd.setCursor(0, 1); lcd.print("                ");
      lcd.setCursor(0, 1);
      lcd.print("T:"); lcd.print(temperatura); lcd.print((char)223); lcd.print("C");
    }
  }
  
  if (alarmEnabled && now.hour() == ALARM_HOUR && now.minute() == ALARM_MIN && now.second() == 0 && !alarmRinging) {
    mp3.play(alarmTrack);
    alarmRinging = true; 
  }

  if (alarmRinging) {
    lcd.setCursor(0, 1); lcd.print("ALARM! BUTTON!  ");
    if (digitalRead(button_pin) == LOW) {
      mp3.stop();
      alarmRinging = false;
      delay(200);
    }
  }
  
  delay(100);
}


void handleStatus() {
  StaticJsonDocument<256> doc;
  doc["temperature"] = temperatura;
  doc["alarm_enabled"] = alarmEnabled;
  doc["alarm_hour"] = ALARM_HOUR;
  doc["alarm_minute"] = ALARM_MIN;
  doc["alarm_track"] = alarmTrack;
  doc["volume"] = volumeLevel;
  doc["is_ringing"] = alarmRinging;
  String out; serializeJson(doc, out);
  server.send(200, "application/json", out);
}

void handleControl() {
  if (!server.hasArg("plain")) { server.send(400, "text/plain", "Empty"); return; }
    
  StaticJsonDocument<256> doc;
  if (deserializeJson(doc, server.arg("plain"))) {
    server.send(400, "text/plain", "JSON error"); return;
  }
  
  String action = doc["action"] | "";
  
  if (action == "set_alarm") {
    if (doc.containsKey("hour")) ALARM_HOUR = doc["hour"];
    if (doc.containsKey("minute")) ALARM_MIN = doc["minute"];
    if (doc.containsKey("track")) alarmTrack = doc["track"];
    if (doc.containsKey("volume")) { volumeLevel = doc["volume"]; mp3.volume(volumeLevel); }
    if (doc.containsKey("enabled")) alarmEnabled = doc["enabled"];
    server.send(200, "text/plain", "OK");
  }
  else if (action == "stop") {
    mp3.stop(); alarmRinging = false;
    server.send(200, "text/plain", "Stopped");
  }
  else if (action == "play_track") {
    int t = doc["track"] | 1;
    if (t > 0) { mp3.play(t); server.send(200, "text/plain", "Playing"); }
    else server.send(400, "text/plain", "Bad track");
  }
  else {
    server.send(400, "text/plain", "Unknown");
  }
}