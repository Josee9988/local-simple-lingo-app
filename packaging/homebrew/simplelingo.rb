# Homebrew cask. Put it in a tap (a repository called homebrew-simplelingo) and people install it with:
#   brew install --cask josee9988/simplelingo/simplelingo
# Replace VERSION and the two sha256 values with those of SHA256SUMS.txt of each release.
cask "simplelingo" do
  version "VERSION"
  arch arm: "arm64", intel: "x64"
  sha256 arm: "SHA256_OF_SimpleLingo-macos-arm64.dmg", intel: "SHA256_OF_SimpleLingo-macos-x64.dmg"

  url "https://github.com/josee9988/local-simple-lingo-app/releases/download/v#{version}/SimpleLingo-macos-#{arch}.dmg"
  name "SimpleLingo"
  desc "Learn vocabulary with spaced repetition, on your own computer"
  homepage "https://github.com/josee9988/local-simple-lingo-app"

  app "SimpleLingo.app"
  zap trash: "~/.simplelingo"
end
