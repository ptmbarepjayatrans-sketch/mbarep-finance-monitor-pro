package id.biz.mitraabadi.trader

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import org.json.JSONObject
import java.util.concurrent.Executors

class FloatingRobotService : Service() {
    private var window:WindowManager?=null
    private var bubble:TextView?=null
    private val handler=Handler(Looper.getMainLooper())
    private val io=Executors.newSingleThreadExecutor()
    private var lastTickets:Set<String>?=null
    private var lastPositionLevels:Map<String,String>?=null
    private var lastOrderTickets:Set<String>?=null
    private var lastRiskLocked:Boolean?=null
    private var lastEaState:String?=null
    private var lastOnline:Boolean?=null
    private var offlineNotified=false
    private val poll=object:Runnable{override fun run(){pollStatus();handler.postDelayed(this,30000)}}
    override fun onCreate(){
        super.onCreate()
        val channel="mab_trader_monitor"
        if(Build.VERSION.SDK_INT>=26)getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(channel,"Mitra Abadi Trader",NotificationManager.IMPORTANCE_LOW))
        val alertChannel="mab_trader_alerts"
        if(Build.VERSION.SDK_INT>=26)getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(alertChannel,"Peringatan Trading",NotificationManager.IMPORTANCE_DEFAULT))
        val pending=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        startForeground(2201,Notification.Builder(this,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Mitra Abadi Trader aktif").setContentText("Pemantauan berjalan setiap 30 detik").setContentIntent(pending).setOngoing(true).build())
        window=getSystemService(WINDOW_SERVICE) as WindowManager
        bubble=TextView(this).apply{text="🤖 MAB";textSize=13f;setTextColor(0xFFFFFFFF.toInt());setBackgroundColor(0xFF1769AA.toInt());setPadding(20,14,20,14)
            setOnClickListener{startActivity(Intent(this@FloatingRobotService,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))}}
        val type=if(Build.VERSION.SDK_INT>=26)WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
        params.gravity=Gravity.TOP or Gravity.END;params.x=20;params.y=220
        try{window?.addView(bubble,params)}catch(_:Exception){stopSelf()}
        handler.post(poll)
    }
    private fun pollStatus(){
        io.execute{
            try{
                val s=ApiClient.request(this,"/v1/status");val a=ApiClient.request(this,"/v1/account")
                val tickets=mutableSetOf<String>()
                val levels=mutableMapOf<String,String>()
                val arr=a.optJSONArray("positions")
                if(arr!=null)for(i in 0 until arr.length()){
                    val p=arr.getJSONObject(i);val ticket=p.optString("ticket")
                    tickets.add(ticket);levels[ticket]=p.optString("sl")+"|"+p.optString("tp")
                }
                val old=lastTickets
                if(old!=null){
                    (tickets-old).forEach{notifyUser("Posisi baru terdeteksi","Ticket $it dibuka pada akun MT5.")}
                    (old-tickets).forEach{notifyUser("Posisi berubah","Ticket $it sudah tidak ada pada daftar posisi terbuka.")}
                    val oldLevels=lastPositionLevels?:emptyMap()
                    levels.forEach{(ticket,level)->if(oldLevels.containsKey(ticket)&&oldLevels[ticket]!=level)notifyUser("SL/TP berubah","Ticket $ticket: level perlindungan diperbarui.")}
                }
                lastTickets=tickets;lastPositionLevels=levels
                val orderTickets=mutableSetOf<String>();val orders=a.optJSONArray("orders")
                if(orders!=null)for(i in 0 until orders.length())orderTickets.add(orders.getJSONObject(i).optString("ticket"))
                val previousOrders=lastOrderTickets
                if(previousOrders!=null){
                    (orderTickets-previousOrders).forEach{notifyUser("Pending order baru","Ticket $it ditambahkan.")}
                    (previousOrders-orderTickets).forEach{notifyUser("Pending order berubah","Ticket $it tidak lagi pending.")}
                }
                lastOrderTickets=orderTickets
                val online=s.optBoolean("connected")&&!s.optBoolean("stale")
                if(lastOnline==true&&!online&&!offlineNotified)notifyUser("Koneksi MT5 terputus","VPS atau terminal tidak mengirim data live.")
                if(lastOnline==false&&online)notifyUser("Koneksi MT5 pulih","Data live kembali diterima.")
                offlineNotified=!online;lastOnline=online
                val risk=s.optBoolean("dailyLossLocked")
                if(lastRiskLocked==false&&risk)notifyUser("Proteksi risiko aktif","Daily loss guard menghentikan entry baru.")
                lastRiskLocked=risk
                val eaState=s.optString("ea","UNKNOWN")
                if(lastEaState=="ACTIVE"&&!eaState.startsWith("ACTIVE"))notifyUser("EA berhenti atau tidak terdeteksi","Periksa MT5 dan status Expert Advisor.")
                lastEaState=if(eaState.startsWith("ACTIVE"))"ACTIVE" else eaState
                val text=if(online)"MT5 live • ${tickets.size} posisi" else "VPS/MT5 offline atau data kedaluwarsa"
                val nm=getSystemService(NotificationManager::class.java)
                nm.notify(2201,Notification.Builder(this,"mab_trader_monitor").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Mitra Abadi Trader").setContentText(text).setOngoing(true).build())
                handler.post{bubble?.text=if(online)"🤖 ${tickets.size} posisi" else "🤖 OFFLINE"}
            }catch(e:Exception){
                if(!offlineNotified){notifyUser("Koneksi MT5 terputus","Bridge tidak merespons. Periksa status VPS.");offlineNotified=true}
                handler.post{bubble?.text="🤖 OFFLINE"}
            }
        }
    }
    private fun notifyUser(title:String,message:String){
        val n=Notification.Builder(this,"mab_trader_alerts").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(message).setAutoCancel(true).build()
        getSystemService(NotificationManager::class.java).notify((System.currentTimeMillis()%100000).toInt(),n)
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int)=START_STICKY
    override fun onDestroy(){handler.removeCallbacksAndMessages(null);io.shutdownNow();try{window?.removeView(bubble)}catch(_:Exception){};super.onDestroy()}
    override fun onBind(intent:Intent?):IBinder?=null
}
