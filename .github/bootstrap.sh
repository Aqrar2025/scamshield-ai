#!/usr/bin/env bash
# Rebuilds what is generated: rules, dataset, model, parity vectors, UI strings, fonts, Gradle wrapper.
# Evaluation takes several minutes and has its own step: python ml/evaluate.py && python ml/make_report.py
set -euo pipefail
mkdir -p ml/reports ml/checkpoints ml/data/raw android/app/src/main/res/values android/app/src/main/res/values-ms
pip install -q "scikit-learn==1.9.1" "lightgbm==4.7.0" "numpy" "scipy" phonenumbers "babel==2.18.0" fonttools brotli
python shared/build_shared.py
python ml/prepare_data.py
python ml/train.py
python ml/export_parity.py > /dev/null
python android/tools/build_strings.py
F=android/app/src/main/res/font; mkdir -p $F docs/licences
if [ ! -f $F/atkinson_mono.ttf ]; then
  T=$(mktemp -d); (cd "$T" && npm pack --silent @expo-google-fonts/atkinson-hyperlegible-next@0.4.1 @expo-google-fonts/atkinson-hyperlegible-mono@0.4.1 && for f in *.tgz; do mkdir "${f%.tgz}" && tar xzf "$f" -C "${f%.tgz}"; done)
  sub() { pyftsubset "$(ls "$T"/$1)" --unicodes="U+0020-024F,U+2010-2027,U+2030-203A,U+20AC,U+2212,U+FEFF" --layout-features='*' --output-file="$F/$2.ttf"; }
  sub "*next*/package/400Regular/*.ttf" atkinson_regular; sub "*next*/package/500Medium/*.ttf" atkinson_medium; sub "*next*/package/700Bold/*.ttf" atkinson_bold; sub "*next*/package/800ExtraBold/*.ttf" atkinson_extrabold; sub "*mono*/package/500Medium/*.ttf" atkinson_mono
  cp "$T"/*next*/package/LICENSE_FONT docs/licences/AtkinsonHyperlegible-OFL.txt
fi
if [ ! -f android/gradle/wrapper/gradle-wrapper.jar ]; then T=$(mktemp -d); (cd "$T" && touch settings.gradle && gradle wrapper --gradle-version 8.13 --distribution-type bin -q); mkdir -p android/gradle/wrapper; cp "$T"/gradle/wrapper/* android/gradle/wrapper/; cp "$T"/gradlew "$T"/gradlew.bat android/; fi
chmod +x android/gradlew .github/*.sh
