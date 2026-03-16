# Camel throttle value sample

Camel 4 + Spring Boot + Actuator で、XML DSL の Camel ルートに設定した throttle 値を Web API で取得するサンプルです。

`camelthrottle` エンドポイントは、実行中の Camel ルートから throttle 設定を取り出し、プレースホルダ文字列、プロパティキー、解決後の実効値を 1 つの JSON として返します。

## 前提

- JDK 17
- Maven 3.9+
- Camel 4.10.3.redhat-00019
- Spring Boot 3.x

## ポイント

標準の Actuator だけでは、各ルートに設定した throttle の「どのプロパティキーが使われているか」や「解決後の値」を、そのまま一覧取得する用途には向きません。

このサンプルでは、Spring Boot のカスタム Actuator エンドポイント `camelthrottle` を追加し、Camel の `RouteDefinition` から `ThrottleDefinition` を走査して返します。

Camel ルート自体は `src/main/resources/camel/throttle-routes.xml` に XML DSL で定義しています。

## なぜ独自エンドポイントが必要か

Camel / Spring Boot の標準 Actuator では、実行中ルートの情報や route dump は取得できます。
ただし、要件で欲しいのは「各ルートの throttle 設定だけを、運用しやすい JSON 項目で返すこと」です。

標準の route dump 方式では、次のような課題があります。

- throttle 以外のルート定義もまとめて返るため、利用側で XML や DSL を解析する必要がある
- `{{throttle.xxx}}` のようなキー名を見たいのか、解決後の実効値を見たいのかで dump 設定の扱いが変わる
- 取得結果が Camel の内部表現寄りで、Web API 利用者がそのまま扱いにくい

そのため本サンプルでは、要件に合わせて throttle 情報だけを抽出し、`routeId`、`throttleId`、プレースホルダ文字列、プロパティキー、解決後値を整理して返す独自 Actuator を採用しています。

## 独自 `camelthrottle` が優れている理由

- API の返却形式が固定されるため、呼び出し側が route dump の XML や DSL を解析しなくてよい
- `maxRequestsRaw` / `timePeriodMillisRaw` に加えて `maxRequestsPropertyKey` / `timePeriodMillisPropertyKey` を返すため、「どのキーを使っているか」をそのまま確認できる
- `maxRequestsResolved` と `timePeriodMillisResolved` を返すため、「実効値はいくつか」も同時に確認できる
- `routeId` パラメータで特定ルートだけを取得でき、監視や確認処理に組み込みやすい
- Camel の route dump 設定に依存せず、アプリケーション側の責務で安定したレスポンスを提供できる
- 業務要件に合わせて返却項目を拡張しやすい

## どのように実装したか

実装の考え方は単純で、Camel が保持している実行中のルートモデルを参照し、その中から `ThrottleDefinition` だけを再帰的に抽出しています。

1. Spring Boot の Actuator 拡張として `@Endpoint(id = "camelthrottle")` を定義する
2. `CamelContext` から `Model` を取得し、実行中の `RouteDefinition` 一覧を取得する
3. 各ルートの `ProcessorDefinition` を再帰的に走査し、`ThrottleDefinition` を見つける
4. throttle から最大件数、期間、相関キー、mode などを取り出す
5. `{{...}}` 形式の値からプロパティキーだけを取り出し、`camelContext.resolvePropertyPlaceholders(...)` を使って解決後値も取得する
6. 元値、キー名、解決後値を JSON に詰めて返す

この方式により、ルート定義が XML DSL であっても、Java コード側では Camel の統一モデルとして扱えるため、実行中のルートから安定して throttle 情報を取得できます。

実装ファイルは次の通りです。

- `src/main/java/com/example/actuatorthrottle/actuator/CamelThrottleEndpoint.java`: Actuator エンドポイント本体
- `src/main/resources/camel/throttle-routes.xml`: XML DSL で定義した Camel ルート
- `src/main/resources/application.properties`: ポート、Actuator 公開設定、ルート読込設定、throttle 用プロパティ

## 起動

```bash
mvn spring-boot:run
```

起動ポートは `28080` です。

## 取得方法

全ルート分を取得します。

```bash
curl http://localhost:28080/actuator/camelthrottle
```

特定ルートだけ取得します。

```bash
curl "http://localhost:28080/actuator/camelthrottle?routeId=orders-route"
```

## パラメータ

- `routeId`:
  指定時は該当 Camel ルートだけ返します。未指定時は全ルートを返します。

## フィルタ指定時の返却例

`routeId=orders-route` を指定した例です。

```json
{
  "routeFilter": "orders-route",
  "routeCount": 1,
  "routes": [
    {
      "routeId": "orders-route",
      "inputUri": "From[direct:orders]",
      "throttles": [
        {
          "routeId": "orders-route",
          "throttleId": "orders-throttle",
          "maxRequestsRaw": "{{throttle.orders.maxRequests}}",
          "maxRequestsPropertyKey": "throttle.orders.maxRequests",
          "maxRequestsResolved": "5",
          "timePeriodMillisRaw": "{{throttle.orders.periodMillis}}",
          "timePeriodMillisPropertyKey": "throttle.orders.periodMillis",
          "timePeriodMillisResolved": "1000",
          "correlationExpressionRaw": null,
          "executorService": null,
          "mode": "TotalRequests",
          "asyncDelayed": null
        }
      ]
    }
  ]
}
```

## 返却例

全ルート取得時の例です。

```json
{
  "routeFilter": null,
  "routeCount": 2,
  "routes": [
    {
      "routeId": "orders-route",
      "inputUri": "From[direct:orders]",
      "throttles": [
        {
          "routeId": "orders-route",
          "throttleId": "orders-throttle",
          "maxRequestsRaw": "{{throttle.orders.maxRequests}}",
          "maxRequestsPropertyKey": "throttle.orders.maxRequests",
          "maxRequestsResolved": "5",
          "timePeriodMillisRaw": "{{throttle.orders.periodMillis}}",
          "timePeriodMillisPropertyKey": "throttle.orders.periodMillis",
          "timePeriodMillisResolved": "1000",
          "correlationExpressionRaw": null,
          "executorService": null,
          "mode": "TotalRequests",
          "asyncDelayed": null
        }
      ]
    }
  ]
}
```

## 返却項目

- `routeId`: Camel ルート ID
- `inputUri`: ルートの入力 URI
- `throttleId`: throttle EIP のノード ID
- `maxRequestsRaw`: ルート DSL 上の元値。例: `{{throttle.orders.maxRequests}}`
- `maxRequestsPropertyKey`: `maxRequestsRaw` から抽出したプロパティキー。例: `throttle.orders.maxRequests`
- `maxRequestsResolved`: 実際に解決された値。例: `5`
- `timePeriodMillisRaw`: 期間の元値
- `timePeriodMillisPropertyKey`: `timePeriodMillisRaw` から抽出したプロパティキー
- `timePeriodMillisResolved`: 期間の解決後値
- `correlationExpressionRaw`: correlationExpression を使っている場合の式
- `mode`: throttle mode
- `asyncDelayed`: 非同期遅延の設定値

## 必要な設定

`src/main/resources/application.properties` で、ポート、Actuator 公開設定、XML ルート読み込み設定、throttle 用プロパティを定義しています。

```properties
server.port=28080
management.endpoints.web.exposure.include=health,info,camelthrottle
camel.main.routes-include-pattern=classpath:camel/*.xml

throttle.orders.maxRequests=5
throttle.orders.periodMillis=1000
throttle.payments.maxRequests=2
throttle.payments.periodMillis=3000
```

## 補足

このサンプルは「XML DSL で定義し、プロパティプレースホルダで設定した throttle 値を Actuator で取得する」ことに焦点を当てています。

特に、`{{throttle.orders.maxRequests}}` のような表現から `throttle.orders.maxRequests` を抽出して返すため、「各ルートがどのスロットル値のキーを使っているか」をそのまま確認できます。

`maxRequestsPropertyKey` / `timePeriodMillisPropertyKey` は、値が `{{...}}` のような単純なプロパティプレースホルダで定義されている場合に抽出されます。固定値や複雑な式の場合は `null` になることがあります。

もし throttle 値を固定値ではなく `simple("${header.xxx}")` のような動的式で設定している場合、`maxRequestsResolved` は静的に 1 つの数値へ確定できないため、式文字列の返却が中心になります。
