package com.islamusic.app
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService:MediaSessionService(){
 private var session:MediaSession?=null
 override fun onCreate(){
  super.onCreate()
  val nm=getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel("play","Reproducción",NotificationManager.IMPORTANCE_LOW))
  val pi=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
  val notif=Notification.Builder(this,"play")
   .setContentTitle("Isla Music")
   .setContentText("Reproduciendo")
   .setSmallIcon(android.R.drawable.ic_media_play)
   .setContentIntent(pi)
   .setOngoing(true)
   .build()
  if(Build.VERSION.SDK_INT>=29)startForeground(1001,notif,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
  else startForeground(1001,notif)
  session=MediaSession.Builder(this,PlayerHolder.get(this)).build()
 }
 override fun onGetSession(info:MediaSession.ControllerInfo):MediaSession?=session
 override fun onTaskRemoved(rootIntent:Intent?){
  val p=PlayerHolder.get(this)
  if(!p.playWhenReady||p.mediaItemCount==0)stopSelf()
 }
 override fun onDestroy(){
  session?.release()
  session=null
  super.onDestroy()
 }
}
