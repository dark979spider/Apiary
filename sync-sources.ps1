
$ErrorActionPreference = "Stop"
$dir = "src\main\java\com\dark979spider\apiary"
$files = @("Apiary.java", "ApiaryConfig.java")
$modules = @("1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1", "26.2", "26.3", "26.4")

function Patch($module, $find, $replace) {
    $path = "apiary-$module\$dir\Apiary.java"
    $text = [IO.File]::ReadAllText((Resolve-Path $path))
    if (-not [regex]::IsMatch($text, $find)) {
        throw "Patch for $module didn't match: $find"
    }
    [IO.File]::WriteAllText((Resolve-Path $path), [regex]::Replace($text, $find, $replace))
}

foreach ($m in $modules) {
    foreach ($f in $files) {
        Copy-Item "apiary-universal\$dir\$f" "apiary-$m\$dir\$f" -Force
    }
}

foreach ($m in @("1.21.8", "1.21.9", "1.21.10")) {
    Patch $m 'import net\.minecraft\.resources\.Identifier;' 'import net.minecraft.resources.ResourceLocation;'
    Patch $m 'Identifier AFTER_PROTECTION_PHASE = Identifier\.' 'ResourceLocation AFTER_PROTECTION_PHASE = ResourceLocation.'
}

foreach ($m in @("26.1", "26.2", "26.3", "26.4")) {
    Patch $m 'long days = level\.getDayTime\(\) / 24000L;\s*return \(int\)\(days % 8L\) == 0;' 'return level.getMoonBrightness(pos) >= 0.99F;'
    Patch $m 'long timeOfDay = level\.getDayTime\(\) % 24000;' "long timeOfDay = level.getDefaultClockTime() % 24000;"
}

foreach ($m in @("26.3", "26.4")) {
    Patch $m 'import net\.minecraft\.tags\.BlockTags;' "import net.minecraft.tags.BlockTags;`r`nimport net.minecraft.util.Prediction;"
    Patch $m 'import net\.minecraft\.world\.item\.Items;' "import net.minecraft.world.item.Items;`r`nimport net.minecraft.world.item.component.SwingAnimation;"
    Patch $m 'player\.drop\(stack, false\);' 'player.drop(stack, false, Prediction.SERVER_ONLY);'
    Patch $m 'player\.swing\(hand\);' 'player.swing(hand, SwingAnimation.DEFAULT, false);'
}

foreach ($m in @("26.4")) {
    Patch $m 'import net\.minecraft\.core\.particles\.DustParticleOptions;' "import net.minecraft.core.particles.DustParticleOptions;`r`nimport net.minecraft.core.particles.ItemParticleOption;"
    Patch $m 'ParticleTypes\.ITEM_SNOWBALL,' 'new ItemParticleOption(ParticleTypes.ITEM, Items.SNOWBALL),'
}

Write-Host "Sources synced to $($modules.Count) modules" -ForegroundColor Green
