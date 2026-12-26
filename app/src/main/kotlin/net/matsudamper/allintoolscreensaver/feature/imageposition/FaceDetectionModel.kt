package net.matsudamper.allintoolscreensaver.feature.imageposition

enum class FaceDetectionModel {
    None,
    MlKit,
    AnimeFace,
    ;

    /** 選択中のモデルのファイルがない場合は組み込みのモデルを使う */
    fun resolveAvailable(animeModelState: AnimeFaceModelRepository.State): FaceDetectionModel {
        val animeModelMissing = animeModelState !is AnimeFaceModelRepository.State.Downloaded
        return if (this == AnimeFace && animeModelMissing) MlKit else this
    }
}
