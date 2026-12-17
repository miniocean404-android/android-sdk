# 扫码、相册与播放器分别提供可独立依赖的核心和界面

为让宿主替换界面时保留识别、媒体选择、编辑和播放能力，决定将 qrcode、gallery、media-editor、player 各自组织为同一目录下的 core 和 ui 两个 Gradle 模块。ui 依赖 core，core 不依赖 Compose 或默认界面。编辑器独立提供，避免仅需浏览和选择的宿主必须引入编辑能力。

播放器保留现有 player 和 player-ui 发布坐标。相册复用播放核心，自行提供相册预览控件。
