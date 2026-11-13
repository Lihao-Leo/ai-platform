FROM harbor.01lb.vip/common/maven:3.6 AS builder

WORKDIR /build
COPY . .

RUN --mount=type=cache,id=maven-cache,target=/root/.m2/repository \
    mvn -s /root/.m2/settings-docker.xml clean package -U -Dmaven.test.skip=true

FROM registry.cn-hangzhou.aliyuncs.com/k1s/openjdk:11.0.21

ARG jasypt_encryption_key
ARG service
ARG environment
ENV service=${service}
ENV environment=${environment}

WORKDIR /ems

COPY --from=builder /build/*-web/target/*.jar ${service}.jar

ENV JAVA_OPTS="-XX:+HeapDumpOnOutOfMemoryError \
   -XX:ErrorFile=/opt/${service}/hs_err_pid_%p.log \
   -XX:HeapDumpPath=/opt/${service}/java.hprof \
   -Xlog:gc*=debug:file=/opt/${service}/java-gc.log:utctime,level,tags:filecount=1,filesize=50M \
   -XX:+UseContainerSupport \
   -XX:InitialRAMPercentage=50.0 \
   -XX:MaxRAMPercentage=50.0 \
   -XX:MaxDirectMemorySize=1g \
   -XX:+UseG1GC \
   -Xdebug \
   -Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=0.0.0.0:5000 \
   -Duser.timezone=GMT+08"

ENV APM="-javaagent:agent/skywalking-agent.jar -Dskywalking.agent.service_name=ai-knowledge-server -Dskywalking.collector.backend_service=10.44.3.229:11800"

ENV JASYPT="-Djasypt.encryptor.password=$jasypt_encryption_key"

CMD java ${JASYPT} ${JAVA_OPTS} ${APM} -jar ${service}.jar --spring.profiles.active=$profiles
