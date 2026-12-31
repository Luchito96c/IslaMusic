package com.islamusic.app

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay

data class Song(val id:Long,val title:String,val artist:String,val duration:Long,val uri:Uri,val art:Uri)

fun fmt(ms:Long):String{val s=(ms/1000).coerceAtLeast(0);return "%d:%02d".format(s/60,s%60)}

class MainActivity:ComponentActivity(){
 override fun onCreate(b:Bundle?){super.onCreate(b);setContent{App()}}
}

@Composable
fun App(){
 val ctx=LocalContext.current
 var songs by remember{mutableStateOf<List<Song>>(emptyList())}
 var index by remember{mutableIntStateOf(-1)}
 var playing by remember{mutableStateOf(false)}
 var pos by remember{mutableLongStateOf(0L)}
 var shuffle by remember{mutableStateOf(false)}
 var repeat by remember{mutableStateOf(false)}

 val player=remember{ExoPlayer.Builder(ctx).build()}
 DisposableEffect(Unit){onDispose{player.release()}}

 fun load(){
  val list=mutableListOf<Song>()
  val cols=arrayOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.DURATION,MediaStore.Audio.Media.ALBUM_ID)
  ctx.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,cols,MediaStore.Audio.Media.IS_MUSIC+"!=0",null,MediaStore.Audio.Media.TITLE+" ASC")?.use{c->
   while(c.moveToNext()){
    val id=c.getLong(0);val album=c.getLong(4)
    list.add(Song(id,c.getString(1)?:"Sin título",c.getString(2)?:"Desconocido",c.getLong(3),
     ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,id),
     ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"),album)))
   }
  }
  songs=list
 }

 val perm=if(Build.VERSION.SDK_INT>=33)Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(it)load()}
 LaunchedEffect(Unit){
  if(ContextCompat.checkSelfPermission(ctx,perm)==PackageManager.PERMISSION_GRANTED)load() else launcher.launch(perm)
 }
 LaunchedEffect(index){
  while(true){pos=player.currentPosition;playing=player.isPlaying;delay(500)}
 }
 LaunchedEffect(player){
  player.addListener(object:Player.Listener{
   override fun onMediaItemTransition(item:MediaItem?,reason:Int){index=player.currentMediaItemIndex}
  })
 }

 fun playAt(i:Int){
  if(player.mediaItemCount!=songs.size){
   player.setMediaItems(songs.map{MediaItem.fromUri(it.uri)})
   player.prepare()
  }
  index=i;player.seekTo(i,0);player.play();playing=true
 }

 Box(Modifier.fillMaxSize().background(Color(0xFF0B1220))){
  if(index<0||songs.isEmpty()){
   Column(Modifier.fillMaxSize().padding(16.dp)){
    Text("Isla Music",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    LazyColumn{
     itemsIndexed(songs){i,s->
      Row(Modifier.fillMaxWidth().clickable{playAt(i)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
       Art(s,56)
       Spacer(Modifier.width(12.dp))
       Column(Modifier.weight(1f)){
        Text(s.title,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(s.artist,color=Color.Gray,maxLines=1,overflow=TextOverflow.Ellipsis)
       }
       Text(fmt(s.duration),color=Color.Gray)
      }
     }
    }
   }
  }else{
   val s=songs[index.coerceIn(0,songs.lastIndex)]
   Column(Modifier.fillMaxSize().padding(top=16.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp)){
     Text("⌄",color=Color.White,fontSize=32.sp,modifier=Modifier.clickable{index=-1})
    }
    Spacer(Modifier.height(16.dp))
    Art(s,300)
    Spacer(Modifier.height(24.dp))
    Text(s.title,color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(horizontal=24.dp))
    Text(s.artist,color=Color.Gray,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(horizontal=24.dp))
    Spacer(Modifier.height(24.dp))

    Row(Modifier.fillMaxWidth().padding(horizontal=24.dp),Arrangement.SpaceBetween){
     Text("⇄",color=if(shuffle)Color(0xFF29D8FF) else Color.Gray,fontSize=28.sp,modifier=Modifier.clickable{shuffle=!shuffle;player.shuffleModeEnabled=shuffle})
     Text("↻",color=if(repeat)Color(0xFF29D8FF) else Color.Gray,fontSize=28.sp,modifier=Modifier.clickable{repeat=!repeat;player.repeatMode=if(repeat)Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF})
    }
    Spacer(Modifier.height(10.dp))
    Column(Modifier.padding(horizontal=24.dp)){
     val frac=if(s.duration>0)(pos.toFloat()/s.duration).coerceIn(0f,1f) else 0f
     Row(Modifier.fillMaxWidth().height(64.dp).pointerInput(s.id){detectTapGestures{off->player.seekTo(((off.x/size.width).coerceIn(0f,1f)*s.duration).toLong())}},Arrangement.SpaceBetween,Alignment.CenterVertically){
      for(i in 0 until 48){
       val h=12+((i*37)%44)
       Box(Modifier.width(4.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(if(i/48f<=frac)Color(0xFF29D8FF) else Color.Gray.copy(0.6f)))
      }
     }
     Row(Modifier.fillMaxWidth()){Text(fmt(pos),color=Color.White,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(fmt(s.duration),color=Color.White,fontWeight=FontWeight.Bold)}
    }
    Spacer(Modifier.weight(1f))
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),Arrangement.SpaceEvenly,Alignment.CenterVertically){
     GlassBtn("⏮",58){player.seekToPreviousMediaItem()}
     GlassBtn("↺\n10",58){player.seekTo((player.currentPosition-10000).coerceAtLeast(0))}
     GlassBtn(if(playing)"❚❚" else "▶",96){if(player.isPlaying)player.pause() else player.play();playing=!playing}
     GlassBtn("↻\n15",58){player.seekTo(player.currentPosition+15000)}
     GlassBtn("⏭",58){player.seekToNextMediaItem()}
    }
    Spacer(Modifier.height(32.dp))
   }
  }
 }
}

@Composable
fun Art(s:Song,size:Int){
 val ctx=LocalContext.current
 AsyncImage(
  model=ImageRequest.Builder(ctx).data(s.art).size(256,256).crossfade(false).build(),
  contentDescription=null,
  contentScale=ContentScale.Crop,
  modifier=Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(Color.DarkGray)
 )
}

@Composable
fun GlassBtn(t:String,size:Int,onClick:()->Unit){
 Box(Modifier.size(size.dp).clip(CircleShape).background(Color.White.copy(0.12f)).clickable{onClick()},contentAlignment=Alignment.Center){
  Text(t,color=Color.White,fontSize=if(size>80)32.sp else 20.sp,fontWeight=FontWeight.Bold)
 }
}
