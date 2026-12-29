set -eu
classes=$(mktemp -d)
trap 'rm -f "$classes"/example/*.class; rmdir "$classes"/example "$classes"' EXIT
javac -proc:none --release 21 -d "$classes" src/main/java/example/*.java src/test/java/example/*.java
java -cp "$classes" example.Acceptance
javac -proc:none --release 21 -d "$classes" src/main/java/example/Api.java src/main/java/example/Worker.java src/main/java/example/Service.java src/test/java/example/Acceptance.java StoreOrderCheck.java
java -cp "$classes" example.StoreOrderCheck
