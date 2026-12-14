# Android 组件缺口

2026-12-14 对照 [Ant Design React 组件总览](https://ant.design/components/overview-cn/)。按目录名逐项核对 73 项，排除 6 个 Pro 条目。以独立可复用交互为准，同类不表示 API 和全部功能一致。Android 侧 Toast、Sweep 等独有入口不重复计数。

| 状态 | 项目 |
| --- | --- |
| 已有同类 14 | Button、Dropdown、Tabs、Checkbox、Input、Select、Slider、Switch、Card、Collapse（Accordion）、Popover、Drawer、Message、Modal（Dialog） |
| 部分覆盖 9 | Menu 有操作菜单，缺导航层级。AutoComplete 有多源搜索。DatePicker、TimePicker 有滚轮。Form 有单字段校验。Badge 有动态字标。Segmented 可用 Tabs 模拟。Spin 内置于异步按钮。ConfigProvider 有主题配置。 |
| 缺少，建议先做 | Radio、InputNumber、Alert、Popconfirm、Notification、Progress、Tag、Tooltip、Skeleton、Empty、Avatar |
| 输入与选择 | Cascader、ColorPicker、Mentions、Rate、Transfer、TreeSelect、Upload |
| 导航和布局 | FloatButton、Divider、Flex、Grid、Layout、Masonry、Space、Splitter、Anchor、Breadcrumb、Pagination、Steps、Affix |
| 展示与反馈 | Calendar、Carousel、Descriptions、Image、Listy、QRCode、Statistic、Table、Timeline、Tour、Tree、Result、Watermark |
| 基础和辅助 | Icon、Typography、App、BorderBeam、Util |
| 已废弃 1 | List，优先评估 Listy |

缺少独立封装共 49 项。移动端建议先补表单单选、数字步进和反馈组件。布局、图标、排版、虚拟列表可以复用 Compose 原生能力。表格、穿梭框和分栏拖动按大屏业务需求排期。顶部短消息和底部轻提示都不覆盖带标题、详情和操作区的 Notification。
