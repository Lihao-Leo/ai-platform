FROM openjdk:11.0.16-jdk

# 声明环境变量
# DIST_TYPE：服务包类型
# DIST_NAME：服务名称
# DX_SERVICE_NAME：服务名称（skywalking调用）
# LOG_DIR：日志路径
# DEFAULT_OPTS：默认启动参数，用于指定启动参数
ENV DIST_TYPE=jar \
    DIST_NAME=ai-knowledge-server \
    DX_SERVICE_NAME="ai-knowledge-server"

# 拷贝jar包到镜像的指定位置中
COPY *-web/target/*.jar /ai-knowledge-server.jar
