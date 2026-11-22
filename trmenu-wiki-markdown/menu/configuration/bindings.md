> For the complete documentation index, see [llms.txt](https://trmenu.trixey.cc/llms.txt). Markdown versions of documentation pages are available by appending `.md` to page URLs; this page is available as [Markdown](https://trmenu.trixey.cc/menu/configuration/bindings.md).

# 绑定

绑定菜单到快捷命令打开 & 物品特征

## 示例

```yaml
#
# 菜单绑定的快捷打开方式
#
Bindings:
  # 绑定命令, 支持正则
  Commands:
    - 'tester'
  # 绑定到物品特征
  Items:
    - 'material:compass'
```

## 注意

* 绑定命令支持**正则匹配**，例如 添加 (?i) 前缀可以忽略大小写
* 绑定命令支持**空格 & 其它参数**，插件将自动匹配并读取玩家提供的真实参数
* 了解绑定 **物品特征** 的详细写法，请查看下面章节

{% content-ref url="/pages/-MS\_y8xbTLvSweiRhVmv" %}
[物品特征](/usage/item-matchers.md)
{% endcontent-ref %}
