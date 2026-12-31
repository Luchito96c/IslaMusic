package com.islamusic.app
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.core.view.*
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import kotlinx.coroutines.*

data class Song(val id:Long,val title:String,val artist:String,val album:String,val folder:String,val uri:Uri,val art:Uri,val duration:Long,val added:Long)

fun loadSongs(ctx:Context):List<Song>{
 val out=mutableListOf<Song>()
 val vols=if(Build.VERSION.SDK_INT>=29)MediaStore.getExternalVolumeNames(ctx) else setOf("external")
 for(v in vols){
  val col=MediaStore.Audio.Media.getContentUri(v)
  val proj=arrayOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.ALBUM,MediaStore.Audio.Media.ALBUM_ID,MediaStore.Audio.Media.DURATION,MediaStore.Audio.Media.DATA,MediaStore.Audio.Media.DATE_ADDED)
  try{ctx.contentResolver.query(col,proj,"${MediaStore.Audio.Media.IS_MUSIC} != 0",null,null)?.use{c->
   while(c.moveToNext()){
    val data=c.getString(6)?:""
    val folder=data.substringBeforeLast('/').substringAfterLast('/').ifBlank{"Música"}
    out.add(Song(c.getLong(0),c.getString(1)?:"Sin título",c.getString(2)?:"Desconocido",c.getString(3)?:"Sin álbum",folder,ContentUris.withAppendedId(col,c.getLong(0)),ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"),c.getLong(4)),c.getLong(5),c.getLong(7)))
   }}}catch(e:Exception){}
 }
 return out.distinctBy{it.uri}
}
fun fmt(ms:Long):String{val s=(ms/1000).coerceAtLeast(0);return "%d:%02d".format(s/60,s%60)}

class MainActivity:ComponentActivity(){
 override fun onCreate(b:Bundle?){super.onCreate(b)
  WindowCompat.setDecorFitsSystemWindows(window,false)
  window.statusBarColor=android.graphics.Color.TRANSPARENT
  window.navigationBarColor=android.graphics.Color.TRANSPARENT
  window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  setContent{MaterialTheme{App()}}
 }
}

@Composable fun App(){
 val ctx=LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("isa",Context.MODE_PRIVATE)}
 var songs by remember{mutableStateOf<List<Song>>(emptyList())}
 var tab by remember{mutableStateOf("Canciones")}
 var query by remember{mutableStateOf("")}
 var showSearch by remember{mutableStateOf(false)}
 var showMenu by remember{mutableStateOf(false)}
 var showPlayer by remember{mutableStateOf(false)}
 var sort by remember{mutableStateOf("Título")}
 var folderSel by remember{mutableStateOf<String?>(null)}
 var albumSel by remember{mutableStateOf<String?>(null)}
 var current by remember{mutableStateOf<Song?>(null)}
 var queue by remember{mutableStateOf<List<Song>>(emptyList())}
 var playing by remember{mutableStateOf(false)}
 var pos by remember{mutableLongStateOf(0L)}
 var dur by remember{mutableLongStateOf(0L)}
 var shuffle by remember{mutableStateOf(false)}
 var repeat by remember{mutableStateOf(false)}
 var liked by remember{mutableStateOf(prefs.getStringSet("liked",emptySet())?.toSet()?:emptySet())}
 val player=remember{ExoPlayer.Builder(ctx).build()}
 fun toggleLike(s:Song){liked=if(s.id.toString() in liked)liked-s.id.toString() else liked+s.id.toString();prefs.edit().putStringSet("liked",liked).apply()}
 fun playSong(s:Song,list:List<Song>){queue=list;current=s;player.setMediaItem(MediaItem.fromUri(s.uri));player.prepare();player.play();playing=true}
 fun next(auto:Boolean=false){if(queue.isEmpty()||current==null)return;if(auto&&repeat){player.seekTo(0);player.play();return};val i=queue.indexOf(current);playSong(if(shuffle)queue.random() else queue[(i+1)%queue.size],queue)}
 fun prev(){if(queue.isEmpty()||current==null)return;val i=queue.indexOf(current);playSong(queue[(i-1+queue.size)%queue.size],queue)}
 val perm=if(Build.VERSION.SDK_INT>=33)Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
 var hasPerm by remember{mutableStateOf(ContextCompat.checkSelfPermission(ctx,perm)==PackageManager.PERMISSION_GRANTED)}
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){hasPerm=it}
 LaunchedEffect(Unit){if(!hasPerm)launcher.launch(perm)}
 LaunchedEffect(hasPerm){if(hasPerm)songs=withContext(Dispatchers.IO){loadSongs(ctx)}}
 LaunchedEffect(current,playing){while(true){pos=player.currentPosition;dur=player.duration.coerceAtLeast(0);if(player.playbackState==ExoPlayer.STATE_ENDED)next(true);delay(500)}}
 val base=when{
  folderSel!=null->songs.filter{it.folder==folderSel}
  albumSel!=null->songs.filter{it.album==albumSel}
  tab=="Me gusta"->songs.filter{it.id.toString() in liked}
  else->songs
 }
 val filtered=base.filter{query.isBlank()||it.title.contains(query,true)||it.artist.contains(query,true)||it.album.contains(query,true)}
 val list=when(sort){"Artista"->filtered.sortedBy{it.artist.lowercase()}"Recientes"->filtered.sortedByDescending{it.added}"Duración"->filtered.sortedByDescending{it.duration}else->filtered.sortedBy{it.title.lowercase()}}

 Box(Modifier.fillMaxSize()){
  Image(painterResource(R.drawable.fondo),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
  Box(Modifier.fillMaxSize().background(Color.Black.copy(0.35f)))
  if(showPlayer&&current!=null){
   PlayerScreen(current!!,playing,pos,dur,shuffle,repeat,current!!.id.toString() in liked,
    onBack={showPlayer=false},onLike={toggleLike(current!!)},
    onPlay={if(playing)player.pause() else player.play();playing=!playing},
    onNext={next()},onPrev={prev()},onShuffle={shuffle=!shuffle},onRepeat={repeat=!repeat},
    onSeek={player.seekTo(it.toLong());pos=it.toLong()})
  }else{
   Column(Modifier.fillMaxSize().statusBarsPadding()){
    Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
     Image(painterResource(R.drawable.logo),null,Modifier.size(52.dp).clip(CircleShape),contentScale=ContentScale.Crop)
     Spacer(Modifier.width(10.dp))
     Column(Modifier.weight(1f)){Text("Isla Music",color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold);Text("${songs.size} canciones",color=Color.White.copy(0.8f),fontSize=13.sp)}
     GlassBtn("⌕",46){showSearch=!showSearch;if(!showSearch)query=""}
     Spacer(Modifier.width(8.dp));GlassBtn("☰",46){showMenu=true}
    }
    if(showSearch){
     OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=16.dp),placeholder={Text("Buscar canción o artista",color=Color.Gray)},singleLine=true,shape=RoundedCornerShape(24.dp),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedContainerColor=Color.Black.copy(0.5f),unfocusedContainerColor=Color.Black.copy(0.5f)))
     Spacer(Modifier.height(8.dp))
    }
    if(folderSel!=null||albumSel!=null){
     Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
      Text(folderSel?:albumSel?:"",color=Color.White,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
      TextButton(onClick={folderSel=null;albumSel=null}){Text("Volver",color=Color(0xFF29D8FF))}
     }
    }
    Box(Modifier.weight(1f)){
     when{
      !hasPerm->Text("Acepta el permiso para ver tu música",color=Color.White,modifier=Modifier.align(Alignment.Center))
      tab=="Álbumes"&&albumSel==null->{
       val albums=songs.groupBy{it.album}.entries.sortedBy{it.key.lowercase()}
       LazyVerticalGrid(GridCells.Fixed(2),Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        items(albums){e->Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(0.45f)).clickable{albumSel=e.key}.padding(10.dp)){
         AsyncImage(e.value.first().art,null,Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)),contentScale=ContentScale.Crop)
         Spacer(Modifier.height(6.dp));Text(e.key,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold);Text("${e.value.size} canciones",color=Color.Gray,fontSize=12.sp)
        }}
       }
      }
      tab=="Biblioteca"&&folderSel==null->{
       val folders=songs.groupBy{it.folder}.entries.sortedBy{it.key.lowercase()}
       LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        items(folders){e->Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(0.45f)).clickable{folderSel=e.key}.padding(14.dp),verticalAlignment=Alignment.CenterVertically){
         Text("📁",fontSize=28.sp);Spacer(Modifier.width(12.dp))
         Column{Text(e.key,color=Color.White,fontWeight=FontWeight.Bold);Text("${e.value.size} canciones",color=Color.Gray,fontSize=12.sp)}
        }}
       }
      }
      else->LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
       items(list,key={it.uri.toString()}){s->SongRow(s,s==current,s.id.toString() in liked,{playSong(s,list)},{toggleLike(s)})}
      }
     }
    }
    if(current!=null){
     Row(Modifier.fillMaxWidth().padding(horizontal=12.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(0.55f)).border(1.dp,Color.White.copy(0.25f),RoundedCornerShape(22.dp)).clickable{showPlayer=true}.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
      AsyncImage(current!!.art,null,Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),contentScale=ContentScale.Crop)
      Spacer(Modifier.width(10.dp))
      Column(Modifier.weight(1f)){Text(current!!.title,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold);Text(current!!.artist,color=Color.Gray,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=12.sp)}
      GlassBtn(if(playing)"❚❚" else "▶",44){if(playing)player.pause() else player.play();playing=!playing}
      Spacer(Modifier.width(6.dp));GlassBtn("⏭",44){next()}
     }
    }
    BottomBar(tab){tab=it;folderSel=null;albumSel=null}
   }
  }
  if(showMenu){
   Box(Modifier.fillMaxSize().background(Color.Black.copy(0.55f)).clickable{showMenu=false}){
    Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(280.dp).clip(RoundedCornerShape(topStart=28.dp,bottomStart=28.dp)).background(Color(0xFF101820).copy(0.95f)).clickable{}.padding(20.dp)){
     Spacer(Modifier.height(30.dp))
     Row(verticalAlignment=Alignment.CenterVertically){Image(painterResource(R.drawable.logo),null,Modifier.size(56.dp).clip(CircleShape),contentScale=ContentScale.Crop);Spacer(Modifier.width(10.dp));Column{Text("Isla Music",color=Color.White,fontWeight=FontWeight.Bold,fontSize=20.sp);Text("Tu música, tu isla",color=Color.Gray,fontSize=12.sp)}}
     Spacer(Modifier.height(24.dp))
     Text("ORDENAR POR",color=Color(0xFF29D8FF),fontSize=12.sp,fontWeight=FontWeight.Bold)
     for(o in listOf("Título","Artista","Recientes","Duración")){
      Row(Modifier.fillMaxWidth().clickable{sort=o;showMenu=false}.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
       Text(if(sort==o)"●" else "○",color=Color(0xFF29D8FF));Spacer(Modifier.width(10.dp));Text(o,color=Color.White)
      }
     }
     Spacer(Modifier.height(16.dp))
     Text("Canciones: ${songs.size}",color=Color.White);Text("Me gusta: ${liked.size}",color=Color.White);Text("Álbumes: ${songs.map{it.album}.distinct().size}",color=Color.White);Text("Carpetas: ${songs.map{it.folder}.distinct().size}",color=Color.White)
     Spacer(Modifier.weight(1f));Text("Hecha para ti ♫",color=Color.Gray,fontSize=12.sp)
    }
   }
  }
 }
}

@Composable fun SongRow(s:Song,active:Boolean,liked:Boolean,onClick:()->Unit,onLike:()->Unit){
 Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if(active)Color(0xFF0E4A5A).copy(0.75f) else Color.Black.copy(0.42f)).border(1.dp,Color.White.copy(0.15f),RoundedCornerShape(18.dp)).clickable{onClick()}.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
  AsyncImage(s.art,null,Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)),contentScale=ContentScale.Crop)
  Spacer(Modifier.width(12.dp))
  Column(Modifier.weight(1f)){Text(s.title,color=if(active)Color(0xFF29D8FF) else Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold);Text("${s.artist} • ${fmt(s.duration)}",color=Color.Gray,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=12.sp)}
  Text(if(liked)"★" else "☆",color=if(liked)Color(0xFFFFC107) else Color.Gray,fontSize=24.sp,modifier=Modifier.clickable{onLike()}.padding(6.dp))
 }
}

@Composable fun BottomBar(tab:String,onTab:(String)->Unit){
 val items=listOf(Triple("Canciones","♫","Todas"),Triple("Me gusta","★","Me gusta"),Triple("Álbumes","▦","Álbumes"),Triple("Biblioteca","☰","Biblioteca"))
 Row(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(0.45f)).border(1.dp,Color.White.copy(0.25f),RoundedCornerShape(28.dp)).padding(vertical=8.dp),Arrangement.SpaceEvenly){
  for(item in items){
   val sel=tab==item.first
   val scale by animateFloatAsState(if(sel)1.35f else 1f,spring(Spring.DampingRatioMediumBouncy,Spring.StiffnessLow),label="i")
   Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable{onTab(item.first)}.padding(horizontal=8.dp)){
    Text(item.second,fontSize=20.sp,color=if(sel)Color(0xFF29D8FF) else Color.Gray,modifier=Modifier.scale(scale))
    Text(item.third,fontSize=12.sp,color=if(sel)Color(0xFF29D8FF) else Color.Gray)
   }
  }
 }
}

@Composable fun GlassBtn(icon:String,size:Int,onClick:()->Unit){
 Box(Modifier.size(size.dp).clip(CircleShape).background(Color.Black.copy(0.45f)).border(1.dp,Color.White.copy(0.30f),CircleShape).clickable{onClick()},Alignment.Center){
  Text(icon,color=Color.White,fontSize=(size/3).sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
 }
}

@Composable fun PlayerScreen(s:Song,playing:Boolean,pos:Long,dur:Long,shuffle:Boolean,repeat:Boolean,liked:Boolean,onBack:()->Unit,onLike:()->Unit,onPlay:()->Unit,onNext:()->Unit,onPrev:()->Unit,onShuffle:()->Unit,onRepeat:()->Unit,onSeek:(Float)->Unit){
 val trans=rememberInfiniteTransition(label="p")
 val scale by trans.animateFloat(1f,if(playing)1.04f else 1f,infiniteRepeatable(tween(900),RepeatMode.Reverse),label="s")
 Column(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
   GlassBtn("⌄",46,onBack);Spacer(Modifier.weight(1f));Text("Reproduciendo",color=Color.White,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));GlassBtn(if(liked)"★" else "☆",46,onLike)
  }
  Spacer(Modifier.height(28.dp))
  AsyncImage(s.art,null,Modifier.size(300.dp).scale(scale).clip(RoundedCornerShape(32.dp)).border(2.dp,Color.White.copy(0.35f),RoundedCornerShape(32.dp)),contentScale=ContentScale.Crop)
  Spacer(Modifier.height(24.dp))
  Text(s.title,color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold,maxLines=2,textAlign=TextAlign.Center)
  Text(s.artist,color=Color.White.copy(0.75f),fontSize=16.sp,maxLines=1)
  Spacer(Modifier.height(18.dp))
  Slider(value=pos.toFloat(),onValueChange=onSeek,valueRange=0f..dur.coerceAtLeast(1).toFloat(),colors=SliderDefaults.colors(thumbColor=Color(0xFF29D8FF),activeTrackColor=Color(0xFF29D8FF)))
  Row(Modifier.fillMaxWidth()){Text(fmt(pos),color=Color.White);Spacer(Modifier.weight(1f));Text(fmt(dur),color=Color.White)}
  Spacer(Modifier.height(14.dp))
  Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly,Alignment.CenterVertically){
   Text("🔀",fontSize=24.sp,modifier=Modifier.alpha(if(shuffle)1f else 0.4f).clickable{onShuffle()}.padding(8.dp))
   GlassBtn("⏮",58,onPrev)
   Box(Modifier.size(78.dp).clip(CircleShape).background(Color(0xFF29D8FF)).clickable{onPlay()},Alignment.Center){Text(if(playing)"❚❚" else "▶",color=Color.Black,fontSize=28.sp,fontWeight=FontWeight.Bold)}
   GlassBtn("⏭",58,onNext)
   Text("🔁",fontSize=24.sp,modifier=Modifier.alpha(if(repeat)1f else 0.4f).clickable{onRepeat()}.padding(8.dp))
  }
 }
}
