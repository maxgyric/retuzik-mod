#!/usr/bin/env bash
JAR=build/moddev/artifacts/neoforge-21.1.267.jar
./gradlew compileJava -q > /dev/null 2>&1 || true
GECKO=$(find ~/.gradle -name 'geckolib-neoforge-1.21.1-*.jar' ! -name '*sources*' | head -1)
SRC=$(find ~/.gradle -name 'geckolib-neoforge-1.21.1-*sources*.jar' | head -1)
echo "gecko=$GECKO src=$SRC"
CP="$JAR:$GECKO"
if [ -n "$SRC" ]; then
  unzip -p "$SRC" software/bernie/geckolib/renderer/layer/BlockAndItemGeoLayer.java | sed -n '1,200p'
  unzip -p "$SRC" software/bernie/geckolib/util/RenderUtil.java | grep -n "translateAndRotateMatrixForBone\|prepMatrixForBone\|translateToPivotPoint\|translateAwayFromPivotPoint\|rotateMatrixAroundBone" -A12 | head -120
  unzip -p "$SRC" software/bernie/geckolib/renderer/GeoRenderer.java | grep -n "renderRecursively" -A40 | head -80
  unzip -p "$SRC" software/bernie/geckolib/renderer/GeoEntityRenderer.java | grep -n "preRender\|applyRotations\|scale(" -A6 | head -80
else
  javap -c -p -cp "$CP" software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer | head -200
  javap -c -p -cp "$CP" software.bernie.geckolib.util.RenderUtil | grep -A40 "translateAndRotateMatrixForBone\|prepMatrixForBone" | head -120
fi
javap -c -p -cp "$CP" net.minecraft.client.renderer.entity.layers.ItemInHandLayer | grep -A60 "renderArmWithItem" | head -70
