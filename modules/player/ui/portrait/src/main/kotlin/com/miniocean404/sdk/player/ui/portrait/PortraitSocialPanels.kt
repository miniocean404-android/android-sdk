package com.miniocean404.sdk.player.ui.portrait

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

public data class PortraitComment(
    val id: String,
    val author: String,
    val text: String,
    val liked: Boolean = false,
    val likes: Int = 0,
)

/** [items] 按宿主顺序展示，每条评论须有唯一的 id。发送和点赞由宿主更新列表。 */
public data class PortraitComments(
    val items: List<PortraitComment>,
    val onSend: (String) -> Unit,
    val onLike: (PortraitComment) -> Unit,
)

public data class PortraitShareAction(
    val label: String,
    val onClick: () -> Unit,
)

@Composable
internal fun CommentList(
    comments: PortraitComments,
    episode: Int,
) {
    var draft by rememberSaveable(episode) { mutableStateOf("") }
    val focus = LocalFocusManager.current

    fun send() {
        if (draft.isBlank()) return
        comments.onSend(draft.trim())
        draft = ""
        focus.clearFocus()
    }
    Column(Modifier.fillMaxSize()) {
        if (comments.items.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("还没有评论", color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("portrait.comment.list")) {
                items(comments.items, key = { it.id }) { comment ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.size(32.dp).background(Color(0xFFFFEFE2), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(comment.author.take(1), color = Color(0xFF994914), fontSize = 14.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(comment.author, color = Color.Gray, fontSize = 13.sp)
                            Text(comment.text, color = Color(0xFF222222), fontSize = 15.sp, lineHeight = 22.sp)
                        }
                        Row(
                            Modifier
                                .testTag("portrait.comment.like.${comment.id}")
                                .clickable { comments.onLike(comment) }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (comment.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                if (comment.liked) "取消点赞" else "点赞",
                                Modifier.size(20.dp),
                                if (comment.liked) Tangerine else Color.Gray,
                            )
                            if (comment.likes > 0) Text(" ${comment.likes}", color = Color.Gray, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag("portrait.comment.input")
                        .semantics { contentDescription = "评论内容" }
                        .background(Color(0xFFF5F5F5), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                textStyle = TextStyle(color = Color.Black, fontSize = 15.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                maxLines = 3,
                decorationBox = { field ->
                    Box {
                        if (draft.isEmpty()) Text("说点什么…", color = Color.Gray, fontSize = 15.sp)
                        field()
                    }
                },
            )
            TextButton(::send, Modifier.testTag("portrait.comment.send"), enabled = draft.isNotBlank()) {
                Text("发送", color = if (draft.isBlank()) Color.Gray else Color(0xFFB5480B))
            }
        }
    }
}

@Composable
internal fun ShareOptions(
    actions: List<PortraitShareAction>,
    onShare: (() -> Unit)?,
    close: () -> Unit,
) {
    LazyRow(Modifier.fillMaxWidth().testTag("portrait.share.actions"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(actions) { index, action ->
            ShareItem(action.label, "action.$index") {
                close()
                action.onClick()
            }
        }
        if (onShare != null) {
            item {
                ShareItem("系统分享", "system") {
                    close()
                    onShare()
                }
            }
        }
    }
}

@Composable
private fun ShareItem(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(76.dp)
            .testTag("portrait.share.$tag")
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(52.dp).background(if (tag == "system") Color(0xFF444444) else Tangerine, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Share, null, Modifier.size(26.dp), Color.White)
        }
        Text(label, color = Color.Black, fontSize = 13.sp, maxLines = 2)
    }
}
