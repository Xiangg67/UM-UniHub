UniHub needs one extra library to read WhatsApp/Telegram notifications:
the SQLite JDBC driver (sqlite-jdbc). Everything else uses only the JDK.

It is already included in this folder as sqlite-jdbc.jar (version 3.54.1.0).
If it is ever missing:

1. Download sqlite-jdbc-3.54.1.0.jar from Maven Central:
   https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.54.1.0/sqlite-jdbc-3.54.1.0.jar
2. Save it in this folder and rename it to: sqlite-jdbc.jar

Without it UniHub still runs. Only the WhatsApp/Telegram source shows
"SQLite driver missing" on the Sources page.
