package com.islamusic.app
import android.content.*
import androidx.core.content.ContextCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.*

class PlaybackService:MediaSessionService(){
 private var session:MediaSession?=null
 override fun onCreate(){
  super.onCreate()
  val p=getPlayer(this)
  session=MediaSession.Builder(this,p).build()
  setMediaNotificationProvider(DefaultMediaNotification.Provider(this).apply{
   setSmallIcon(android.R.drawable.ic_media_play)
  })
 }
 override fun onGetSession(info:MediaSession.ControllerInfo)=session
 override fun onTaskRemoved(rootIntent:Intent?){
  if(player?.isPlaying!=true)stopSelf()
  super.onTaskRemoved(rootIntent)
 }
 override fun onDestroy(){
  session?.release()
  session=null
  player?.release()
  player=null
  super.onDestroy()
 }
 companion object{
  private var player:ExoPlayer?=null
  fun getPlayer(ctx:Context):ExoPlayer{
   if(player==null){
    player=ExoPlayer.Builder(ctx.applicationContext).build()
    ContextCompat.startForegroundService(ctx,Intent(ctx,PlaybackService::class.java))
   }
   return player!!
  }
 }
}
