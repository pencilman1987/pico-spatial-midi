# PICO Spatial MIDI 演奏台

这是原 Web MIDI 键盘模拟器的原生 PICO Spatial SDK 版本。项目使用 Kotlin、PICO Spatial SDK 0.13.3 和 SpatialUI，以 Shared Space 模式运行，原有项目文件未被覆盖。

## 功能

- 37 键、三个八度的空间钢琴键盘
- 6 种本地合成音色
- 音量、BPM、±2 八度移调和节拍器
- 8 个鼓垫
- 本地录音、回放与 JSON 导出
- 控制器悬停反馈和触觉反馈

## APK

实机测试 APK 位于：

`app/build/outputs/apk/deviceTest/PicoSpatialMidi-3D-v1.1.2-debug.apk`

该构建使用独立包名 `com.haisnap.resonancestage3d`，不会覆盖同一设备上的旧 MIDI 或乐谱应用。

## 安装和启动

```bash
./gradlew packageSpatialDeviceTest
pico-cli app install ./app/build/outputs/apk/deviceTest/PicoSpatialMidi-3D-v1.1.2-debug.apk
pico-cli app launch com.haisnap.resonancestage3d --activity com.haisnap.spatialmidi.platform.LaunchActivity
```

也可以使用 ADB：

```bash
adb install -r ./app/build/outputs/apk/deviceTest/PicoSpatialMidi-3D-v1.1.2-debug.apk
adb shell am start -n com.haisnap.resonancestage3d/com.haisnap.spatialmidi.platform.LaunchActivity
```

APK 目前使用 debug 签名，适合模拟器和真机侧载测试；如需上架或对外发布，还需配置正式签名。
