RENTPROOF - EXTERNAL LIBRARIES DIRECTORY
=========================================

Place your MySQL Connector JAR file here:
- Included: mysql-connector-j-8.3.0.jar (or any 8.x/9.x connector)

Download link:
https://dev.mysql.com/downloads/connector/j/
Or via Maven Central:
https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/8.3.0/mysql-connector-j-8.3.0.jar

Compile and run RentProof Console from the project root:
javac --release 17 -d bin -cp ".;lib/*;backend/src/main/resources" (Get-ChildItem -Path backend/src/main/java -Filter *.java -Recurse).FullName
java -cp "bin;lib/*;backend/src/main/resources" com.rentproof.RentProofConsole
