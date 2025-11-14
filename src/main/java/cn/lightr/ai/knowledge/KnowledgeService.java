package cn.lightr.ai.knowledge;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Lightr
 * @Description 知识库服务 高层知识库管理服务
 */
@Slf4j
@Service
public class KnowledgeService {

    private final VectorStore vectorStore;
    private final EmbeddingService embeddingService;
    private final Map<String, KnowledgeBase> knowledgeBases = new ConcurrentHashMap<>();

    public KnowledgeService(VectorStore vectorStore, EmbeddingService embeddingService) {
        this.vectorStore = vectorStore;
        this.embeddingService = embeddingService;
    }

    /**
     * 创建知识库
     */
    public Mono<KnowledgeBase> createKnowledgeBase(String name, String description, String embeddingModel) {
        return Mono.fromCallable(() -> {
            String id = UUID.randomUUID().toString();

            KnowledgeBase kb = KnowledgeBase.builder()
                    .id(id)
                    .name(name)
                    .description(description)
                    .embeddingModel(embeddingModel)
                    .dimension(1536) // 默认维度
                    .build();

            knowledgeBases.put(id, kb);
            return kb;
        }).flatMap(kb ->
                vectorStore.createKnowledgeBase(kb.getId())
                        .thenReturn(kb)
        );
    }

    /**
     * 添加文档到知识库
     */
    public Mono<Document> addDocument(String knowledgeBaseId, String title, String content, String source) {
        return embeddingService.embed(content)
                .map(embedding -> {
                    Document doc = Document.builder()
                            .id(UUID.randomUUID().toString())
                            .title(title)
                            .content(content)
                            .source(source)
                            .knowledgeBaseId(knowledgeBaseId)
                            .embedding(embedding)
                            .build();
                    return doc;
                })
                .flatMap(doc ->
                        vectorStore.addDocument(doc)
                                .thenReturn(doc)
                                .doOnSuccess(d -> updateDocumentCount(knowledgeBaseId))
                );
    }

    /**
     * 搜索知识库
     */
    public Flux<SearchResult> search(String knowledgeBaseId, String query, int topK) {
        return vectorStore.search(knowledgeBaseId, query, topK);
    }

    /**
     * 删除文档
     */
    public Mono<Void> deleteDocument(String knowledgeBaseId, String documentId) {
        return vectorStore.deleteDocument(knowledgeBaseId, documentId)
                .doOnSuccess(v -> updateDocumentCount(knowledgeBaseId));
    }

    /**
     * 获取知识库
     */
    public KnowledgeBase getKnowledgeBase(String id) {
        return knowledgeBases.get(id);
    }

    /**
     * 更新文档数量
     */
    private void updateDocumentCount(String knowledgeBaseId) {
        KnowledgeBase kb = knowledgeBases.get(knowledgeBaseId);
        if (kb != null) {
            int count = vectorStore.getDocumentCount(knowledgeBaseId);
            kb.setDocumentCount(count);
            kb.setUpdatedAt(java.time.Instant.now());
        }
    }
}
