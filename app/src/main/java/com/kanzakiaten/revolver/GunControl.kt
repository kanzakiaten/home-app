package com.kanzakiaten.revolver

// 銃の構えのときだけ音量ボタンを撃鉄・引き金にする
object GunControl {
    @Volatile var active = false
    var onCock: (() -> Unit)? = null
    var onFire: (() -> Unit)? = null
}
