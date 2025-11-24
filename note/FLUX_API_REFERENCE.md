
# Reactor Flux API 完整参考指南

## 目录
1. [简介](#简介)
2. [创建操作符](#创建操作符)
3. [转换操作符](#转换操作符)
4. [过滤操作符](#过滤操作符)
5. [组合操作符](#组合操作符)
6. [错误处理操作符](#错误处理操作符)
7. [副作用操作符](#副作用操作符)
8. [时间操作符](#时间操作符)
9. [聚合操作符](#聚合操作符)
10. [订阅操作符](#订阅操作符)
11. [背压控制](#背压控制)
12. [上下文操作](#上下文操作)

---

## 简介

`Flux<T>` 是 Reactor 中表示 **0 到 N 个元素的异步序列**的响应式类型。它实现了 Reactive Streams 的 `Publisher<T>` 接口。

### 基本特性
- **异步非阻塞**：所有操作都是异步执行
- **背压支持**：自动处理生产者和消费者速度不匹配
- **惰性执行**：只有订阅时才开始执行
- **链式调用**：支持流畅的函数式编程风格

---

## 创建操作符

### 1. `Flux.just(...)`
从固定的元素创建 Flux。

```java
Flux<String> flux = Flux.just("A", "B", "C");
// 输出: A, B, C
```

### 2. `Flux.fromIterable()`
从集合创建 Flux。

```java
List<String> list = Arrays.asList("A", "B", "C");
Flux<String> flux = Flux.fromIterable(list);
```

### 3. `Flux.fromArray()`
从数组创建 Flux。

```java
String[] array = {"A", "B", "C"};
Flux<String> flux = Flux.fromArray(array);
```

### 4. `Flux.fromStream()`
从 Java Stream 创建 Flux。

```java
Stream<String> stream = Stream.of("A", "B", "C");
Flux<String> flux = Flux.fromStream(stream);
```

### 5. `Flux.range()`
创建一个整数序列。

```java
Flux<Integer> flux = Flux.range(1, 5);
// 输出: 1, 2, 3, 4, 5
```

### 6. `Flux.interval()`
创建一个定时发射的序列。

```java
Flux<Long> flux = Flux.interval(Duration.ofSeconds(1));
// 每秒发射: 0, 1, 2, 3, ...
```

### 7. `Flux.empty()`
创建一个空的 Flux（立即完成）。

```java
Flux<String> flux = Flux.empty();
```

### 8. `Flux.never()`
创建一个永不发射的 Flux。

```java
Flux<String> flux = Flux.never();
```

### 9. `Flux.error()`
创建一个立即错误的 Flux。

```java
Flux<String> flux = Flux.error(new RuntimeException("Error"));
```

### 10. `Flux.defer()`
延迟创建 Flux，每次订阅时重新创建。

```java
Flux<String> flux = Flux.defer(() -> Flux.just("A", "B"));
```

### 11. `Flux.create()`
通过编程方式创建 Flux（支持多线程）。

```java
Flux<String> flux = Flux.create(sink -> {
    sink.next("A");
    sink.next("B");
    sink.complete();
});
```

### 12. `Flux.generate()`
通过同步生成方式创建 Flux。

```java
Flux<Integer> flux = Flux.generate(
    () -> 0,  // 初始状态
    (state, sink) -> {
        sink.next(state);
        if (state == 10) sink.complete();
        return state + 1;
    }
);
```

---

## 转换操作符

### 1. `map()`
将每个元素转换为另一个元素。

```java
Flux<Integer> flux = Flux.just(1, 2, 3)
    .map(n -> n * 2);
// 输出: 2, 4, 6
```

### 2. `flatMap()`
将每个元素转换为 Publisher，然后合并所有结果（异步，无序）。

```java
Flux<String> flux = Flux.just("A", "B")
    .flatMap(s -> Flux.just(s + "1", s + "2"));
// 输出: A1, A2, B1, B2 (顺序不保证)
```

### 3. `flatMapSequential()`
类似 `flatMap()`，但保持原始顺序。

```java
Flux<String> flux = Flux.just("A", "B")
    .flatMapSequential(s -> Flux.just(s + "1", s + "2"));
// 输出: A1, A2, B1, B2 (顺序保证)
```

### 4. `concatMap()`
逐个转换，等待前一个完成后再处理下一个（有序）。

```java
Flux<String> flux = Flux.just("A", "B")
    .concatMap(s -> Flux.just(s + "1", s + "2"));
// 输出: A1, A2, B1, B2 (严格有序)
```

### 5. `switchMap()`
转换元素，但只保留最新的序列。

```java
Flux<String> flux = Flux.just("A", "B")
    .switchMap(s -> Flux.just(s + "1", s + "2"));
```

### 6. `cast()`
类型转换。

```java
Flux<Number> flux = Flux.just(1, 2, 3)
    .cast(Number.class);
```

### 7. `index()`
为每个元素添加索引。

```java
Flux<Tuple2<Long, String>> flux = Flux.just("A", "B", "C")
    .index();
// 输出: (0, A), (1, B), (2, C)
```

### 8. `timestamp()`
为每个元素添加时间戳。

```java
Flux<Tuple2<Long, String>> flux = Flux.just("A", "B")
    .timestamp();
```

---

## 过滤操作符

### 1. `filter()`
过滤元素。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .filter(n -> n % 2 == 0);
// 输出: 2, 4, 6, 8, 10
```

### 2. `filterWhen()`
异步过滤。

```java
Flux<Integer> flux = Flux.range(1, 5)
    .filterWhen(n -> Mono.just(n % 2 == 0));
```

### 3. `take()`
取前 N 个元素。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .take(3);
// 输出: 1, 2, 3
```

### 4. `takeLast()`
取最后 N 个元素。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .takeLast(3);
// 输出: 8, 9, 10
```

### 5. `takeWhile()`
取元素直到条件不满足。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .takeWhile(n -> n < 5);
// 输出: 1, 2, 3, 4
```

### 6. `takeUntil()`
取元素直到条件满足（包含满足条件的元素）。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .takeUntil(n -> n == 5);
// 输出: 1, 2, 3, 4, 5
```

### 7. `skip()`
跳过前 N 个元素。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .skip(5);
// 输出: 6, 7, 8, 9, 10
```

### 8. `skipLast()`
跳过最后 N 个元素。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .skipLast(3);
// 输出: 1, 2, 3, 4, 5, 6, 7
```

### 9. `skipWhile()`
跳过元素直到条件不满足。

```java
Flux<Integer> flux = Flux.range(1, 10)
    .skipWhile(n -> n < 5);
// 输出: 5, 6, 7, 8, 9, 10
```

### 10. `skipUntil()`
跳过元素直到另一个 Publisher 发射。

```java
Flux<Long> flux = Flux.interval(Duration.ofMillis(100))
    .skipUntil(Mono.delay(Duration.ofSeconds(1)));
```

### 11. `distinct()`
去重。

```java
Flux<Integer> flux = Flux.just(1, 2, 2, 3, 3, 3)
    .distinct();
// 输出: 1, 2, 3
```

### 12. `distinctUntilChanged()`
连续去重。

```java
Flux<Integer> flux = Flux.just(1, 1, 2, 2, 3, 3)
    .distinctUntilChanged();
// 输出: 1, 2, 3
```

### 13. `elementAt()`
获取指定索引的元素。

```java
Mono<Integer> mono = Flux.range(1, 10)
    .elementAt(5);
// 输出: 6
```

### 14. `single()`
获取唯一元素（如果不是唯一则报错）。

```java
Mono<String> mono = Flux.just("A")
    .single();
```

### 15. `singleOrEmpty()`
获取唯一元素或空。

```java
Mono<String> mono = Flux.just("A")
    .singleOrEmpty();
```

---

## 组合操作符

### 1. `concat()`
连接多个 Publisher（按顺序）。

```java
Flux<String> flux = Flux.concat(
    Flux.just("A", "B"),
    Flux.just("C", "D")
);
// 输出: A, B, C, D
```

### 2. `concatWith()`
连接另一个 Publisher。

```java
Flux<String> flux = Flux.just("A", "B")
    .concatWith(Flux.just("C", "D"));
// 输出: A, B, C, D
```

### 3. `merge()`
合并多个 Publisher（交错）。

```java
Flux<String> flux = Flux.merge(
    Flux.just("A", "B"),
    Flux.just("C", "D")
);
// 输出: A, C, B, D (可能交错)
```

### 4. `mergeWith()`
合并另一个 Publisher。

```java
Flux<String> flux = Flux.just("A", "B")
    .mergeWith(Flux.just("C", "D"));
```

### 5. `zip()`
将多个 Publisher 的元素组合成元组。

```java
Flux<Tuple2<String, Integer>> flux = Flux.zip(
    Flux.just("A", "B", "C"),
    Flux.just(1, 2, 3)
);
// 输出: (A, 1), (B, 2), (C, 3)
```

### 6. `zipWith()`
与另一个 Publisher 组合。

```java
Flux<Tuple2<String, Integer>> flux = Flux.just("A", "B", "C")
    .zipWith(Flux.just(1, 2, 3));
```

### 7. `combineLatest()`
组合多个 Publisher 的最新值。

```java
Flux<String> flux = Flux.combineLatest(
    Flux.interval(Duration.ofMillis(100)),
    Flux.interval(Duration.ofMillis(200)),
    (a, b) -> a + ":" + b
);
```

### 8. `startWith()`
在序列开始前添加元素。

```java
Flux<String> flux = Flux.just("B", "C")
    .startWith("A");
// 输出: A, B, C
```

### 9. `append()`
在序列结束后添加元素。

```java
Flux<String> flux = Flux.just("A", "B")
    .concatWithValues("C");
// 输出: A, B, C
```

---

## 错误处理操作符

### 1. `onErrorReturn()`
发生错误时返回默认值。

```java
Flux<String> flux = Flux.just("A", "B")
    .concatWith(Flux.error(new RuntimeException()))
    .onErrorReturn("DEFAULT");
// 输出: A, B, DEFAULT
```

### 2. `onErrorResume()`
发生错误时切换到另一个 Publisher。

```java
Flux<String> flux = Flux.just("A", "B")
    .concatWith(Flux.error(new RuntimeException()))
    .onErrorResume(e -> Flux.just("C", "D"));
// 输出: A, B, C, D
```

### 3. `onErrorContinue()`
发生错误时继续处理后续元素。

```java
Flux<Integer> flux = Flux.just(1, 2, 0, 3)
    .map(n -> 10 / n)
    .onErrorContinue((e, obj) -> {
        System.out.println("Error with: " + obj);
    });
// 输出: 10, 5, 3
```

### 4. `onErrorMap()`
将错误转换为另一个错误。

```java
Flux<String> flux = Flux.error(new IllegalArgumentException())
    .onErrorMap(e -> new RuntimeException("Wrapped", e));
```

### 5. `retry()`
发生错误时重试。

```java
Flux<String> flux = Flux.just("A")
    .concatWith(Flux.error(new RuntimeException()))
    .retry(3);
```

### 6. `retryWhen()`
自定义重试策略。

```java
Flux<String> flux = Flux.just("A")
    .retryWhen(Retry.backoff(3, Duration.ofSeconds(1)));
```

### 7. `timeout()`
设置超时。

```java
Flux<Long> flux = Flux.interval(Duration.ofSeconds(2))
    .timeout(Duration.ofSeconds(1));
// 1秒后超时
```

---

## 副作用操作符

### 1. `doOnNext()`
每次发射元素时执行操作。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .doOnNext(s -> System.out.println("Next: " + s));
```

### 2. `doOnError()`
发生错误时执行操作。

```java
Flux<String> flux = Flux.error(new RuntimeException())
    .doOnError(e -> System.out.println("Error: " + e));
```

### 3. `doOnComplete()`
完成时执行操作。

```java
Flux<String> flux = Flux.just("A", "B")
    .doOnComplete(() -> System.out.println("Complete"));
```

### 4. `doOnSubscribe()`
订阅时执行操作。

```java
Flux<String> flux = Flux.just("A", "B")
    .doOnSubscribe(s -> System.out.println("Subscribed"));
```

### 5. `doOnCancel()`
取消时执行操作。

```java
Flux<String> flux = Flux.just("A", "B")
    .doOnCancel(() -> System.out.println("Cancelled"));
```

### 6. `doOnTerminate()`
终止时执行操作（完成或错误）。

```java
Flux<String> flux = Flux.just("A", "B")
    .doOnTerminate(() -> System.out.println("Terminated"));
```

### 7. `doFinally()`
最终执行操作（无论如何都会执行）。

```java
Flux<String> flux = Flux.just("A", "B")
    .doFinally(signal -> System.out.println("Finally: " + signal));
```

### 8. `log()`
记录所有信号。

```java
Flux<String> flux = Flux.just("A", "B")
    .log();
```

---

## 时间操作符

### 1. `delay()`
延迟每个元素的发射。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .delayElements(Duration.ofSeconds(1));
// 每个元素延迟1秒
```

### 2. `delaySequence()`
延迟整个序列的开始。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .delaySequence(Duration.ofSeconds(2));
```

### 3. `delaySubscription()`
延迟订阅。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .delaySubscription(Duration.ofSeconds(1));
```

### 4. `sample()`
定期采样。

```java
Flux<Long> flux = Flux.interval(Duration.ofMillis(100))
    .sample(Duration.ofSeconds(1));
// 每秒采样一次
```

### 5. `timeout()`
超时处理。

```java
Flux<Long> flux = Flux.interval(Duration.ofSeconds(2))
    .timeout(Duration.ofSeconds(1))
    .onErrorReturn(-1L);
```

### 6. `elapsed()`
测量每个元素的时间间隔。

```java
Flux<Tuple2<Long, String>> flux = Flux.just("A", "B", "C")
    .delayElements(Duration.ofMillis(100))
    .elapsed();
// 输出: (时间间隔ms, 元素)
```

---

## 聚合操作符

### 1. `reduce()`
将所有元素聚合为一个值。

```java
Mono<Integer> mono = Flux.range(1, 5)
    .reduce((a, b) -> a + b);
// 输出: 15
```

### 2. `reduceWith()`
带初始值的聚合。

```java
Mono<Integer> mono = Flux.range(1, 5)
    .reduceWith(() -> 10, (a, b) -> a + b);
// 输出: 25 (10 + 1 + 2 + 3 + 4 + 5)
```

### 3. `collect()`
收集元素到集合。

```java
Mono<List<String>> mono = Flux.just("A", "B", "C")
    .collect(Collectors.toList());
```

### 4. `collectList()`
收集为 List。

```java
Mono<List<String>> mono = Flux.just("A", "B", "C")
    .collectList();
```

### 5. `collectMap()`
收集为 Map。

```java
Mono<Map<String, Integer>> mono = Flux.just("A", "B", "C")
    .collectMap(s -> s, String::length);
// 输出: {A=1, B=1, C=1}
```

### 6. `collectMultimap()`
收集为 MultiMap（支持重复键）。

```java
Mono<Map<Integer, Collection<String>>> mono = Flux.just("A", "BB", "CCC")
    .collectMultimap(String::length);
```

### 7. `count()`
计数。

```java
Mono<Long> mono = Flux.just("A", "B", "C")
    .count();
// 输出: 3
```

### 8. `all()`
检查是否所有元素满足条件。

```java
Mono<Boolean> mono = Flux.range(1, 5)
    .all(n -> n > 0);
// 输出: true
```

### 9. `any()`
检查是否有任何元素满足条件。

```java
Mono<Boolean> mono = Flux.range(1, 5)
    .any(n -> n > 3);
// 输出: true
```

### 10. `hasElements()`
检查是否有元素。

```java
Mono<Boolean> mono = Flux.just("A")
    .hasElements();
// 输出: true
```

---

## 订阅操作符

### 1. `subscribe()`
订阅 Flux。

```java
Flux.just("A", "B", "C")
    .subscribe(
        value -> System.out.println(value),  // onNext
        error -> System.err.println(error),  // onError
        () -> System.out.println("Done")     // onComplete
    );
```

### 2. `subscribeOn()`
指定订阅线程。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .subscribeOn(Schedulers.parallel());
```

### 3. `publishOn()`
指定发射线程（下游操作符）。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .publishOn(Schedulers.boundedElastic());
```

### 4. `block()`
阻塞等待完成（仅用于测试）。

```java
List<String> list = Flux.just("A", "B", "C")
    .collectList()
    .block();
```

### 5. `blockFirst()`
阻塞获取第一个元素。

```java
String first = Flux.just("A", "B", "C")
    .blockFirst();
// 输出: A
```

### 6. `blockLast()`
阻塞获取最后一个元素。

```java
String last = Flux.just("A", "B", "C")
    .blockLast();
// 输出: C
```

---

## 背压控制

### 1. `onBackpressureBuffer()`
使用缓冲区处理背压。

```java
Flux<Integer> flux = Flux.range(1, 1000)
    .onBackpressureBuffer(100);
```

### 2. `onBackpressureDrop()`
丢弃无法处理的元素。

```java
Flux<Integer> flux = Flux.range(1, 1000)
    .onBackpressureDrop(dropped ->
        System.out.println("Dropped: " + dropped)
    );
```

### 3. `onBackpressureLatest()`
只保留最新的元素。

```java
Flux<Integer> flux = Flux.range(1, 1000)
    .onBackpressureLatest();
```

### 4. `limitRate()`
限制请求速率。

```java
Flux<Integer> flux = Flux.range(1, 100)
    .limitRate(10);
// 每次只请求10个元素
```

### 5. `buffer()`
将元素缓冲到集合。

```java
Flux<List<Integer>> flux = Flux.range(1, 10)
    .buffer(3);
// 输出: [1,2,3], [4,5,6], [7,8,9], [10]
```

### 6. `window()`
将元素分组为 Flux 窗口。

```java
Flux<Flux<Integer>> flux = Flux.range(1, 10)
    .window(3);
```

### 7. `groupBy()`
按键分组。

```java
Flux<GroupedFlux<Integer, Integer>> flux = Flux.range(1, 10)
    .groupBy(n -> n % 2);
// 分组: 偶数一组，奇数一组
```

---

## 上下文操作

### 1. `contextWrite()`
写入上下文。

```java
Flux<String> flux = Flux.just("A", "B")
    .contextWrite(Context.of("key", "value"));
```

### 2. `transformDeferredContextual()`
基于上下文转换。

```java
Flux<String> flux = Flux.just("A", "B")
    .transformDeferredContextual((f, ctx) ->
        f.map(s -> s + ctx.get("suffix"))
    )
    .contextWrite(Context.of("suffix", "!"));
```

---

## 调试和测试

### 1. `checkpoint()`
添加调试检查点。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .checkpoint("Before map")
    .map(String::toLowerCase)
    .checkpoint("After map");
```

### 2. `hide()`
隐藏 Flux 身份（用于测试）。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .hide();
```

### 3. `name()`
为序列命名（用于调试）。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .name("myFlux");
```

### 4. `tag()`
添加标签（用于监控）。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .tag("category", "user-input");
```

---

## 高级操作符

### 1. `share()`
共享订阅（多播）。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .share();
```

### 2. `cache()`
缓存所有元素。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .cache();
```

### 3. `replay()`
重放元素。

```java
ConnectableFlux<String> flux = Flux.just("A", "B", "C")
    .replay();
flux.connect();  // 开始发射
```

### 4. `publish()`
转换为热序列。

```java
ConnectableFlux<String> flux = Flux.just("A", "B", "C")
    .publish();
```

### 5. `refCount()`
引用计数（自动连接/断开）。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .publish()
    .refCount(2);  // 2个订阅者时连接
```

### 6. `repeat()`
重复序列。

```java
Flux<String> flux = Flux.just("A", "B")
    .repeat(2);
// 输出: A, B, A, B, A, B
```

### 7. `repeatWhen()`
条件重复。

```java
Flux<String> flux = Flux.just("A", "B")
    .repeatWhen(companion -> companion.delayElements(Duration.ofSeconds(1)));
```

### 8. `as()`
转换整个 Flux。

```java
Mono<List<String>> mono = Flux.just("A", "B", "C")
    .as(f -> f.collectList());
```

### 9. `transform()`
静态转换。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .transform(f -> f.map(String::toLowerCase));
```

### 10. `transformDeferred()`
延迟转换（每次订阅时应用）。

```java
Flux<String> flux = Flux.just("A", "B", "C")
    .transformDeferred(f -> f.map(String::toLowerCase));
```

---

## 实际应用示例

### 示例 1: Spring AI 流式响应处理

```java
@Override
public Flux<StreamChunk> chatStream(EngineChatRequest request) {
    return Flux.defer(() -> {
        List<Message> messages = convertToSpringAIMessages(request);
        ChatOptions options = buildChatOptions(request);
        Prompt prompt = new Prompt(messages, options);
        
        AtomicInteger index = new AtomicInteger(0);
        
        return chatClient.prompt(prompt)
            .stream()
            .chatResponse()
            .flatMap(response -> {
                // 提取内容和推理
                String content = response.getResult().getOutput().getText();
                String reasoning = extractReasoning(response);
                
                // 构建 StreamChunk
                if (reasoning != null) {
                    return Flux.just(
                        StreamChunk.reasoning(reasoning),
                        StreamChunk.content(content)
                    );
                }
                return Flux.just(StreamChunk.content(content));
            })
            .concatWith(Flux.just(StreamChunk.done("stop")))
            .doOnError(e -> log.error("Stream error", e))
            .onErrorResume(e -> Flux.just(
                StreamChunk.error(e.getMessage())
            ));
    });
}
```

### 示例 2: 带重试和超时的 API 调用

```java
Flux<Response> apiCall = Flux.defer(() -> callExternalAPI())
    .timeout(Duration.ofSeconds(10))
    .retry(3)
    .onErrorResume(TimeoutException.class,
        e -> Flux.just(Response.timeout()))
    .doOnNext(response -> log.info("Response: {}", response))
    .doOnError(e -> log.error("API call failed", e));
```

### 示例 3: 批量处理

```java
Flux<Result> batchProcess = Flux.fromIterable(items)
    .buffer(100)  // 每批100个
    .flatMap(batch -> processBatch(batch), 4)  // 并发4个批次
    .doOnNext(result -> log.info("Processed: {}", result))
    .onErrorContinue((e, item) ->
        log.warn("Failed to process: {}", item, e)
    );
```

### 示例 4: 限流处理

```java
Flux<Data> rateLimited = Flux.fromIterable(requests)
    .delayElements(Duration.ofMillis(100))  // 每100ms一个
    .limitRate(10)  // 限制请求速率
    .flatMap(request -> processRequest(request))
    .retry(3);
```

---

## 常见模式

### 模式 1: 转换并过滤

```java
Flux<String> result = source
    .map(String::toUpperCase)
    .filter(s -> s.length() > 2)
    .distinct();
```

### 模式 2: 错误处理

```java
Flux<String> result = source
    .onErrorResume(e -> Flux.just("default"))
    .retry(3)
    .timeout(Duration.ofSeconds(5));
```

### 模式 3: 组合多个源

```java
Flux<String> result = Flux.merge(
    source1.map(s -> "A:" + s),
    source2.map(s -> "B:" + s)
);
```

### 模式 4: 聚合和收集

```java
Mono<Map<String, List<Item>>> result = source
    .groupBy(Item::getCategory)
    .flatMap(group -> group.collectList()
        .map(list -> Tuples.of(group.key(), list)))
    .collectMap(Tuple2::getT1, Tuple2::getT2);
```

---

## 最佳实践

1. **避免阻塞操作**：使用 `subscribeOn()` 和 `publishOn()` 管理线程
2. **正确处理错误**：使用 `onErrorResume()` 而不是 `onErrorReturn()`
3. **使用 `defer()` 延迟执行**：避免过早创建资源
4. **合理使用背压**：根据场景选择 `buffer`、`drop` 或 `latest`
5. **记录日志**：使用 `doOnNext()`、`doOnError()` 等副作用操作符
6. **测试时使用 StepVerifier**：而不是 `block()`

---

## 参考资源

- [Reactor 官方文档](https://projectreactor.io/docs/core/release/reference/)
- [Reactor Javadoc](https://projectreactor.io/docs/core/release/api/)
- [Spring WebFlux 文档](https://docs.spring.io/spring-framework/docs/current/reference/html/web-reactive.html)
