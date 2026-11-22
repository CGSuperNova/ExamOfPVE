> For the complete documentation index, see [llms.txt](https://trmenu.trixey.cc/llms.txt). Markdown versions of documentation pages are available by appending `.md` to page URLs; this page is available as [Markdown](https://trmenu.trixey.cc/menu/icon/display.md).

# 显示

图标的显示属性（子图标 & 默认图标 通用）

## 示例

```yaml
  # 图标 Id
  'Close':
    # 显示属性更新频率
    update: []
    # 显示部分
    display:
      # 材质，支持多个，动态更新
      material: '' 
      # 名称，支持多个，动态更新
      name: ''
      # Lore 描述，支持多组，动态更新
      lore: []
      # NBT
      nbt:
        key: value
      # 物品标签, List 形式
      flags: []
      # 物品数量
      amount: ''
      # 发光效果
      shiny: 'true'

```
