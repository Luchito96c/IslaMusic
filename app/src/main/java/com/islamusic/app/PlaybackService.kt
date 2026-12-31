package com.islamusic.app
import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media3.exoplayer.ExoPlayer
class PlaybackService:Service(){
 companion object{
  private var player:ExoPlayer?=null
  fun getPlayer(ctx:Context):ExoPlayer{
   if(player==null)player=ExoPlayer.Builder(ctx.applicationContext).build()
   return player!!
  }
 }
 override fun onBind(intent:Intent?):IBinder?=null
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  val ch="isla_music"
  if(Build.VERSION.SDK_INT>=26){
   val nm=getSystemService(NotificationManager::class.java)
   nm.createNotificationChannel(NotificationChannel(ch,"Isla Music",NotificationManager.IMPORTANCE_LOW))
  }
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
  val n=NotificationCompat.Builder(this,ch)
   .setContentTitle("Isla Music")
   .setContentText("Reproduciendo en segundo plano")
   .setSmallIcon(android.R.drawable.ic_media_play)
   .setContentIntent(open)
   .setOngoing(true)
   .build()
  startForeground(1,n)
  return START_STICKY
 }
}
