#Step-1
FROM gradle:8.10.2-jdk17@sha256:c2900027f3f0681c2cbfb09d527813851ad67aeafbb409997297efa2df20e748 AS TEMP_BUILD_IMAGE
COPY --chown=gradle:gradle . /home/gradle/src
WORKDIR /home/gradle/src
RUN gradle build --no-daemon

#Step-2
FROM openjdk:17-jdk
ENV ARTIFACT_NAME=storage-lib-1.0.0.jar

#Install Minio Client
RUN chown -R 1000:1000 /usr/local/bin
RUN mkdir /.mc
RUN chown -R 1000:1000 /.mc
COPY --chown=1000:1000 ./mc /usr/local/bin/
RUN chmod +x /usr/local/bin/mc

USER 1000
COPY --from=TEMP_BUILD_IMAGE /home/gradle/src/storage-lib/build/libs/$ARTIFACT_NAME $ARTIFACT_NAME

EXPOSE 7175
CMD java -jar $ARTIFACT_NAME