"""ai-guide-nlp 应用配置（环境变量可覆盖）"""
import os

# 模型
MODEL_NAME = os.getenv("NLP_MODEL_NAME", "BAAI/bge-small-zh-v1.5")
DEVICE = os.getenv("NLP_DEVICE", "cpu")
HF_ENDPOINT = os.getenv("HF_ENDPOINT", "https://hf-mirror.com")

# 意图分类：类目中心向量由每类的触发样例句编码平均得到
# 样例句为冷启动种子（与 ews_ai_intent_config.keywords 同源语义），运营配置后续经接口下发覆盖
DEFAULT_INTENT_SEEDS = {
    "GREETING": ["你好", "您好呀", "在吗", "早上好"],
    "CHAT_CHITCHAT": ["你是谁", "谢谢啦", "闲聊一下", "你叫什么名字"],
    "STORE_CONSULT": ["门店几点开门", "门店地址在哪", "有停车位吗", "怎么到店里"],
    "AFTER_SALES": ["怎么退货", "退款多久到账", "会员积分怎么用", "能换货吗"],
    "COMPLAINT_TRANSFER": ["我要投诉", "转人工", "叫店长来", "给个差评"],
    "PRODUCT_RECOMMEND": ["推荐一款面霜", "有什么好用的精华", "买哪个好", "求推荐防晒"],
    "PRODUCT_CONSULT": ["这款适合我吗", "这两款有什么区别", "这个牌子怎么样", "成分安全吗"],
    "USAGE_CONSULT": ["面霜怎么用", "这个有什么功效", "敏感肌可以用吗", "多久见效"],
    "PRICE_CONSULT": ["这个多少钱", "价格贵不贵", "现在打折吗", "多少钱能拿下"],
    "STOCK_CONSULT": ["这个还有货吗", "有现货吗", "什么时候到货", "是不是缺货"],
    "ACTIVITY_CONSULT": ["现在有什么活动", "满减怎么算", "有优惠券吗", "活动到什么时候"],
    "AVAILABILITY_CONSULT": ["这个下架了吗", "本店有卖吗", "还能买到吗", "店里有没有这个"],
}

# Milvus
MILVUS_URI = os.getenv("MILVUS_URI", "http://host.docker.internal:19530")
MILVUS_COLLECTION = os.getenv("MILVUS_COLLECTION", "guide_sku_activity")
