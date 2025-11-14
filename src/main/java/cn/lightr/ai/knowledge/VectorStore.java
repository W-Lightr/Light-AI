package cn.lightr.ai.knowledge;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * @author Lightr
 * @Description 简单的内存向量数据库实现
 */
@Slf4j
@Component
public class VectorStore {

    private final Map<String, Map<String, Document>> knowledgeBases = new ConcurrentHashMap<>();
    private final EmbeddingService embeddingService;

    public VectorStore(EmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    /**
     * 创建知识库
     */
    public Mono<Void> createKnowledgeBase(String knowledgeBaseId) {
        return Mono.fromRunnable(() -> {
            knowledgeBases.putIfAbsent(knowledgeBaseId, new ConcurrentHashMap<>());
            log.info("创建知识库: {}", knowledgeBaseId);
        });
    }

    /**
     * 添加文档
     */
    public Mono<Void> addDocument(Document document) {
        return Mono.fromRunnable(() -> {
            String


                    kbId = document.getKnowledgeBaseId();
            Map<String, Document> docs = knowledgeBases.get(kbId);
            if (docs == null) {
                throw new IllegalStateException("Knowledge base not found: " + kbId);
            }

            docs.put(document.getId(), document);
            log.debug("添加文档到知识库: {} - {}", kbId, document.getId());
        });
    }

    /**
     * 搜索相似文档
     */
    public Flux<SearchResult> search(String knowledgeBaseId, String query, int topK) {
        return embeddingService.embed(query)
                .flatMapMany(queryEmbedding -> {
                    Map<String, Document> docs = knowledgeBases.get(knowledgeBaseId);
                    if (docs == null) {
                        return Flux.empty();
                    }

                    // 计算所有文档的相似度
                    List<SearchResult> results = docs.values().stream()
                            .map(doc -> {
                                double score = embeddingService.cosineSimilarity(
                                        queryEmbedding,
                                        doc.getEmbedding()
                                );
                                return SearchResult.builder()
                                        .document(doc)
                                        .score(score)
                                        .build();
                            })
                            .sorted((a, b) -> Double.compare(b.getScore(), a.getScore()))
                            .limit(topK)
                            .collect(Collectors.toList());

                    // 设置排名
                    for (int i = 0; i < results.size(); i++) {
                        results.get(i).setRank(i + 1);
                    }

                    return Flux.fromIterable(results);
                });
    }

    /**
     * 删除文档
     */
    public Mono<Void> deleteDocument(String knowledgeBaseId, String documentId) {
        return Mono.fromRunnable(() -> {
            Map<String, Document> docs = knowledgeBases.get(knowledgeBaseId);
            if (docs != null) {
                docs.remove(documentId);
                log.debug("删除文档: {} - {}", knowledgeBaseId, documentId);
            }
        });
    }

    /**
     * 获取知识库文档数量
     */
    public int getDocumentCount(String knowledgeBaseId) {
        Map<String, Document> docs = knowledgeBases.get(knowledgeBaseId);
        return docs != null ? docs.size() : 0;
    }
}
