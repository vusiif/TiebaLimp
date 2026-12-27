package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Stable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Stable
@Entity(
    tableName = "account",
    indices = [
        Index(value = ["uid"], name = "idx_account_uid", unique = true),
        Index(value = ["name"], name = "idx_account_name"),
    ]
)
data class Account @JvmOverloads constructor(
    var uid: String = "",
    var name: String = "",
    var bduss: String = "",
    var tbs: String = "",
    var portrait: String = "",
    var sToken: String = "",
    var cookie: String = "",
    var nameShow: String? = null,
    var intro: String? = null,
    var sex: String? = null,
    var fansNum: String? = null,
    var postNum: String? = null,
    var threadNum: String? = null,
    var concernNum: String? = null,
    var tbAge: String? = null,
    var age: String? = null,
    var birthdayShowStatus: String? = null,
    var birthdayTime: String? = null,
    var constellation: String? = null,
    var tiebaUid: String? = null,
    var loadSuccess: Boolean = false,
    var uuid: String? = "",
    var zid: String? = "",
    @PrimaryKey(autoGenerate = true)
    var id: Int = 0,
) {
    override fun toString(): String {
        return "Account(id=$id, uid=$uid, name=$name, bduss=<redacted>, tbs=<redacted>, " +
            "portrait=$portrait, sToken=<redacted>, cookie=<redacted>, nameShow=$nameShow, " +
            "loadSuccess=$loadSuccess, uuid=$uuid, zid=<redacted>)"
    }
}
